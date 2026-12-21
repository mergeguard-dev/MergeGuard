# 데모 GIF 다시 만들기

`docs/images/demo.gif`는 설치본의 실습실 예약 예제를 실제로 점검하는 화면을 찍은 것이다. 꾸민 화면이 아니라 그때 돈 점검의 결과다.

필요한 것: Node 22, Google Chrome, Docker, 켜져 있는 MergeGuard 서버(예제가 들어 있는 설치본).

```bash
mkdir /tmp/mg-demo && cd /tmp/mg-demo
npm init -y && npm i playwright-core gifenc pngjs
MERGEGUARD_HOME=/tmp/mg-demo/home mergeguard start --no-open --server.port=8090 &
node <저장소>/tools/demo/record-demo.mjs http://127.0.0.1:8090 demo.gif
```

- 쓰던 서버(8080)를 건드리지 않으려고 다른 포트와 다른 작업 폴더(`MERGEGUARD_HOME`)로 켠다. 작업 폴더가 새것이어야 "아직 점검한 적이 없습니다"에서 시작한다.
- 화면은 실제 시간으로 찍는다. 가상 시간으로 찍으면 네 버전 그림의 등장 효과가 멈춰 그림이 빈다.
- 점검이 도는 약 1분은 1.2초마다 한 장씩 찍어 한 장에 0.22초로 줄여 보여 준다.
- 결과가 `VIOLATION`인지 `GET /api/runs`로 확인하고 쓴다. 처음 돌릴 때는 빌드 도구를 받느라 느려서 한쪽 버전의 빌드가 실패해 "판단 보류"가 찍힌 적이 있다. 그때는 한 번 더 돌린다.
- 화면에 개인 경로나 계정 이름이 나오지 않는지 본다. 예제 저장소만 쓰면 나오지 않는다.

지금 GIF에 남은 흠: 누른 자리를 보여 주는 동그라미가 누른 뒤에도 남아 있고, 맨 아래까지 내려간 화면에서 끝난다. 다음에 찍을 때 판정이 보이는 맨 위로 돌아와 끝나게 고친다.
