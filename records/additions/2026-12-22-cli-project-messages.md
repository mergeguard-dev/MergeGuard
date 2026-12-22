# 2026-12-22 터미널 명령의 프로젝트 안내 (점검 문서 1-6, 1-7)

- 1-6: 없는 프로젝트로 `mergeguard check nope a b`를 하면 "쓸 예시 입력이 없습니다"가 나왔다. 이제 "등록되지 않은 프로젝트입니다"와 등록된 프로젝트 목록(없으면 register 안내)을 알리고 종료 코드 1로 끝난다.
- 1-7: init은 저장소의 mergeguard/adapter.json에 쓰고, register는 그것을 작업 폴더의 projects/<id>/adapter.json으로 복사해 그 사본으로 점검한다. doctor와 화면은 사본을 가리킨다. 파일을 옮기지 않고 안내를 맞췄다: init은 끝에 register 뒤 쓰이는 사본의 위치와 GitHub Action은 저장소의 파일을 쓴다는 것을, register는 복사할 때 어느 파일이 쓰이는지를 알린다. Cli.java는 다른 작업(GitHub Action)도 고치고 있어 바꾼 곳을 작게 했다.
