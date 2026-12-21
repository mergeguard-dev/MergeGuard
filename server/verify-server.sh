#!/usr/bin/env bash
# 실행 중인 서버(기본 http://127.0.0.1:8080)에 실제 요청을 보내 접수→완료→재실행→수정본 재검증→거절 경우를 확인한다.
# 사용: server/verify-server.sh [서버 주소]   (server/ 폴더에서 서버를 띄운 상태, notice-lab 생성·runner installDist 완료 후)
set -u
BASE=${1:-http://127.0.0.1:8080}
EX=$(cd "$(dirname "$0")/../examples" && pwd)
DATA=$(cd "$(dirname "$0")" && pwd)/data/runs
j() { python3 -c "import json,sys;d=json.load(sys.stdin);print($1)"; }
body() { # a b fixed parent
  python3 - "$EX/notice-overlap.json" "$@" <<'PY'
import json,sys
inp=json.load(open(sys.argv[1])); a,b,fixed,parent=sys.argv[2:6]
d={'projectId':'notice-lab','a':a,'b':b,'source':'example:notice-overlap','input':inp}
if fixed!='-': d['fixed']=fixed
if parent!='-': d['parentRunId']=parent
print(json.dumps(d))
PY
}
wait_run() {
  for _ in $(seq 1 120); do
    s=$(curl -s "$BASE/api/runs/$1" | j "d['status']")
    [ "$s" = done ] || [ "$s" = failed ] && break
    sleep 3
  done
  curl -s "$BASE/api/runs/$1" | j "' '.join(str(x) for x in [d['runId'],d['kind'],d['status'],d['outcome'],'violations=%s'%d['violationCount'],'parent=%s'%d['parentRunId'],'MERGED=%s'%(d['versions']['MERGED'] or '')[:7],'FIXED=%s'%(d['versions']['FIXED'] or '')[:7],'input=%s'%d['inputSha256'][:12],'%sms'%d['durationMs'],'error=%s'%d['error']])"
}
tree_hash() { (cd "$DATA/$1" && find . -type f ! -name job.json -print0 | sort -z | xargs -0 sha256sum | sha256sum | cut -c1-16); }

echo "== 등록 프로젝트"; curl -s "$BASE/api/projects"; echo
echo "== 1. 실행 (겹치는 구독자)"
R1=$(body feature/department feature/keyword - - | curl -s -X POST -H 'Content-Type: application/json' --data @- "$BASE/api/runs" | j "d['runId']+' '+d['status']")
echo "접수: $R1"; R1=${R1%% *}; wait_run "$R1"
H1=$(tree_hash "$R1"); echo "원본 기록 해시(job.json 제외): $H1"
echo "== 2. 같은 조건 재실행"
R2=$(curl -s -X POST "$BASE/api/runs/$R1/replay" | j "d['runId']"); wait_run "$R2"
curl -s "$BASE/api/runs/$R2" | j "'comparedToParent '+json.dumps(d['comparedToParent'])"
H1b=$(tree_hash "$R1"); echo "재실행 후 원본 기록 해시: $H1b $([ "$H1" = "$H1b" ] && echo 같음 || echo 다름)"
echo "== 3. 수정본 재검증"
R3=$(body feature/department feature/keyword fix/dedupe-recipients "$R1" | curl -s -X POST -H 'Content-Type: application/json' --data @- "$BASE/api/runs" | j "d['runId']"); wait_run "$R3"
curl -s "$BASE/api/runs/$R3" | j "'resolvedInFixed '+str(sorted(set(str(v['resolvedInFixed']) for v in d['violations'])))"
echo "== 4. 버전별 관측·로그"
echo "MERGED observation 바이트 $(curl -s "$BASE/api/runs/$R1/versions/MERGED/observation" | wc -c), build.log 끝 $(curl -s "$BASE/api/runs/$R1/versions/MERGED/log?name=build" | wc -c)바이트"
echo "입력 다운로드 sha256 $(curl -s "$BASE/api/runs/$R1/input" | sha256sum | cut -c1-12)"
echo "== 5. 거절"
for case in "feature/department feature/nope" "--repo feature/keyword"; do
  set -- $case; body "$1" "$2" - - | curl -s -X POST -H 'Content-Type: application/json' --data @- "$BASE/api/runs"; echo
done
python3 -c "import json;d=json.load(open('$EX/notice-overlap.json'));d['students'][0]='student-1';print(json.dumps({'projectId':'notice-lab','a':'feature/department','b':'feature/keyword','input':d}))" | curl -s -X POST -H 'Content-Type: application/json' --data @- "$BASE/api/runs"; echo
echo '{"projectId":"https://example.com/x.git","a":"main","b":"main","input":{}}' | curl -s -X POST -H 'Content-Type: application/json' --data @- "$BASE/api/runs"; echo
curl -s -o /dev/null -w "없는 실행 %{http_code}\n" "$BASE/api/runs/R20990101-000000-0000"
echo "== 목록"; curl -s "$BASE/api/runs?limit=10" | j "'\n'.join(r['runId']+' '+r['kind']+' '+r['status']+' '+str(r['outcome']) for r in d)"
