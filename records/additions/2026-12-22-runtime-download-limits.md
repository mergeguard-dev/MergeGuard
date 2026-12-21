# 실행기 받기의 크기 상한과 디스크 찼을 때 안내 (2026-12-22)

## 바꾼 것
- `OllamaRuntime`: 받는 양에 상한을 둔다. 적어 둔 크기 + max(1MB, 1%). 서버가 알려 준 길이가 이보다 크면 받기 전에 멈추고, 길이를 알리지 않고 계속 보내면 상한에서 끊는다. 두 경우 모두 받던 파일을 지우고 다시 시도하지 않는다(`Refused`).
- `LocalModel`: 실행기를 받거나 풀다가, 또는 모델을 받다가 디스크가 차면(맥·리눅스 "No space left on device", 윈도우 "There is not enough space on the disk", Ollama가 돌려준 같은 문장) 남은 공간, 필요한 공간, 비울 곳을 적은 문장을 보여 주고 `errorCode: LOCAL_MODEL_NO_SPACE`를 함께 준다.
- 연결 화면: `errorCode`가 있으면 그 오류의 안내로 가는 줄을 보여 준다.
- `guides.json`의 LOCAL_MODEL_NO_SPACE: 받는 중에 찬 경우, 먼저 볼 곳, 받은 데까지는 남는다는 점을 더했다.
- README: 상한과 디스크가 찼을 때의 동작을 적었다.

## 확인한 것
- 맥 디스크가 2.6GB라 이 맥에서 빌드하지 않았다. GitHub Actions의 ci로 확인한다.
- 새 테스트 4개: 크다고 알려 오면 받지 않음, 끝없이 보내도 상한에서 끊고 지움, 운영체제별 디스크 찬 문장 알아봄, 모델 받다 디스크가 차면 필요한 공간과 비울 곳과 오류 코드를 줌.

## 판정에 주는 영향
없다. backend, runner, inputgen은 건드리지 않았다.
