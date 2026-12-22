#!/usr/bin/env python3
"""진짜 작은 모델(Ollama)로 앱 안의 자동 준비를 끝까지 한 번 돌리고 결과를 그대로 적는다.

GitHub Actions의 auto-setup-live 작업이 쓴다. 화면이 하는 요청을 그대로 보낸다(그래서 Origin을 붙인다).
연결 파일과 규칙의 승인은 부르지 않는다. 승인은 사람만 한다.

끝난 상태가 done 이거나, 모델이 쓸 만한 초안을 못 써서 failed(AI_FAILED)이면 종료 코드 0이다.
모델의 품질은 이 작업의 합격 조건이 아니고 기록할 대상이다. 그 밖의 실패(멈춤, 다른 오류)는 1이다.

사용법: auto_setup_live.py <서버 주소> <저장소 주소> <브랜치 A> <브랜치 B> <결과 폴더>
"""
import json
import pathlib
import sys
import time
import urllib.error
import urllib.request

BASE, REPO_URL, A, B, OUT = sys.argv[1:6]
OUT = pathlib.Path(OUT)
OUT.mkdir(parents=True, exist_ok=True)
REQUIREMENT = "재고는 처음 수량보다 많아질 수 없다"


def call(method, path, body=None, timeout=120):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=data, method=method,
                                 headers={"Origin": BASE, "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as res:
            text = res.read().decode("utf-8")
            return res.status, json.loads(text) if text else None
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8", "replace")
        try:
            return e.code, json.loads(text)
        except ValueError:
            return e.code, {"raw": text[:500]}


def say(line):
    print(line, flush=True)


def fail(line):
    say("LIVE-RESULT 작업 실패: " + line)
    sys.exit(1)


# 1. 이 PC의 무료 모델 받기와 연결 (화면의 "무료 모델 쓰기"와 같은 요청)
code, body = call("POST", "/api/ai/local/setup", {})
if code >= 400:
    fail(f"모델 준비를 시작하지 못함 {code} {body}")
deadline = time.time() + 20 * 60
while True:
    _, local = call("GET", "/api/ai/local")
    _, ai = call("GET", "/api/ai")
    if local.get("state") == "ready" and ai.get("connected"):
        break
    if local.get("error") or time.time() > deadline:
        fail(f"모델을 받지 못함 {local}")
    time.sleep(5)
say(f"LIVE-MODEL 연결됨 provider={ai.get('provider')} model={ai.get('model')}")
code, test = call("POST", "/api/ai/test", {}, timeout=600)
say(f"LIVE-MODEL 연결 시험 {code} {test}")

# 2. 저장소 받기. 연결 파일이 없는 평범한 Spring Boot 저장소라 뼈대 상태로 들어온다.
code, project = call("POST", "/api/projects/import", {"url": REPO_URL}, timeout=900)
if code != 200:
    fail(f"저장소를 받지 못함 {code} {project}")
pid = project["id"]
_, detail = call("GET", f"/api/projects/{pid}")
say(f"LIVE-PROJECT id={pid} 연결 파일 상태={detail.get('adapterState', {}).get('source')}")

# 3. 자동 준비
started = time.time()
code, state = call("POST", f"/api/projects/{pid}/setup", {"a": A, "b": B, "requirement": REQUIREMENT})
if code >= 400:
    fail(f"자동 준비를 시작하지 못함 {code} {state}")
seen = 0
deadline = time.time() + 50 * 60
while True:
    _, state = call("GET", f"/api/projects/{pid}/setup")
    for entry in state.get("log", [])[seen:]:
        say(f"LIVE-LOG {entry.get('at', '')} {entry.get('text', '')}")
    seen = len(state.get("log", []))
    if state.get("status") in ("done", "failed"):
        break
    if time.time() > deadline:
        (OUT / "setup-state.json").write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
        fail("50분 안에 끝나지 않음")
    time.sleep(10)
took = int(time.time() - started)

_, detail = call("GET", f"/api/projects/{pid}")
_, rules = call("GET", f"/api/projects/{pid}/rules")
(OUT / "setup-state.json").write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
(OUT / "project.json").write_text(json.dumps(detail, ensure_ascii=False, indent=2), encoding="utf-8")
(OUT / "rules.json").write_text(json.dumps(rules, ensure_ascii=False, indent=2), encoding="utf-8")
adapter_file = detail.get("adapterFile")
if adapter_file and pathlib.Path(adapter_file).is_file():
    (OUT / "adapter.json").write_text(pathlib.Path(adapter_file).read_text(encoding="utf-8"), encoding="utf-8")

source = detail.get("adapterState", {}).get("source")
error = state.get("error") or {}
say(f"LIVE-RESULT 상태={state.get('status')} 걸린 시간={took}초 AI 호출={state.get('aiCalls')} "
    f"보낸 파일={state.get('filesSent')} 보낸 글자={state.get('charsSent')} 못 보낸 파일={state.get('filesNotSent')}")
say(f"LIVE-RESULT 연결 시험 통과={state.get('trialPassed')} 연결 파일 상태={source} 오류={error.get('code')} {error.get('message', '')}")
for t in state.get("trials", []):
    said = next((l.strip() for l in (t.get("output") or "").splitlines() if l.strip().startswith("결과:")), "")
    say(f"LIVE-RESULT 시험 {t.get('branch')} 통과={t.get('ok')} {said[:400]}")
for r in state.get("rules", []):
    say(f"LIVE-RESULT 규칙 후보 {r.get('status')} {r.get('id', '')} {r.get('readable', '')} {r.get('reason', '')}")
if not state.get("rules"):
    say("LIVE-RESULT 규칙 후보 없음")

# 승인 전에는 어떤 경우에도 점검에 쓸 수 있는 상태가 아니어야 한다.
if source in ("ai-approved", "human"):
    fail(f"사람이 승인하지 않았는데 연결 파일 상태가 {source}")
if state.get("status") == "done" and source != "ai-draft":
    fail(f"끝났는데 연결 파일 상태가 ai-draft가 아님: {source}")
if state.get("status") == "failed" and error.get("code") != "AI_FAILED":
    fail(f"모델 품질이 아닌 이유로 실패: {error}")
