#!/usr/bin/env python3
"""설치본의 "무료 모델 설치하고 연결"을 진짜로 끝까지 해 본다.

화면이 하는 것과 같은 요청만 보낸다: 준비 요청 한 번, 그 뒤로는 상태만 읽는다.
Ollama가 없는 PC에서 서버가 실행기를 받아 켜고, 모델을 받아 연결하고, 그 모델이 실제로 답하는지 본다.
GitHub Actions의 local-runtime 작업이 윈도우와 맥에서 돌린다. 실행기와 모델을 내려받으므로 평소 테스트에는 넣지 않는다.

쓰는 법: check_local_runtime.py http://127.0.0.1:18080 [기다릴 분]
"""
import json
import sys
import time
import urllib.error
import urllib.request

# 윈도우 러너의 콘솔은 UTF-8이 아니어서 서버가 준 한글 상태를 그대로 찍으면 멈춘다.
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
base = sys.argv[1].rstrip("/")
limit = float(sys.argv[2]) * 60 if len(sys.argv) > 2 else 40 * 60


def call(method, path, body=None, timeout=60):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(base + path, data=data, method=method,
                                 headers={"Origin": base, "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read() or b"null")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"null")


def fail(msg):
    print("FAIL: " + msg, flush=True)
    sys.exit(1)


status, before = call("GET", "/api/ai/local")
print("before:", before, flush=True)
if before["state"] != "not_running":
    fail("this check expects a PC without Ollama running, got " + before["state"])
if not before["runtime"]["canInstall"] or before["runtime"]["installed"]:
    fail("the server does not offer to fetch the runtime here")

status, first = call("POST", "/api/ai/local/setup", {"replace": False})
if status != 200 or first["state"] != "installing":
    fail("setup did not start the runtime download: %s %s" % (status, first))

seen = []
last = ""
start = time.time()
view = first
while time.time() - start < limit:
    status, view = call("GET", "/api/ai/local")
    state = view["state"]
    if not seen or seen[-1] != state:
        seen.append(state)
    total = view.get("total") or 0
    line = "%s %s%%" % (state, int(100 * (view.get("completed") or 0) / total) if total else "-")
    if line != last:
        print("%4ds %s %s" % (time.time() - start, line, view.get("status") or ""), flush=True)
        last = line
    if view.get("error"):
        fail("server reported: " + view["error"])
    if state == "ready":
        break
    time.sleep(5)
else:
    fail("not ready after %d minutes, last: %s" % (limit / 60, view))

print("states:", " > ".join(seen), flush=True)
for want in ("installing", "ready"):
    if want not in seen:
        fail("never saw state " + want)
if not view["runtime"]["installed"]:
    fail("ready, but the runtime is not marked installed")

status, ai = call("GET", "/api/ai")
if not ai.get("connected") or ai.get("provider") != "local" or ai.get("keySet"):
    fail("not connected to the local model: %s" % {k: ai.get(k) for k in ("connected", "provider", "model", "keySet")})
if not ai["baseUrl"].startswith("http://127.0.0.1:"):
    fail("the local model is not on this PC's own address: " + ai["baseUrl"])

# 받은 모델이 실제로 답하는지. 느린 러너에서 모델을 처음 올리는 데 시간이 걸린다.
status, test = call("POST", "/api/ai/test", timeout=600)
if status != 200 or not test.get("ok"):
    fail("the model did not answer: %s %s" % (status, test))
print("PASS: connected to %s in %d seconds, and it answered" % (ai["model"], time.time() - start), flush=True)
