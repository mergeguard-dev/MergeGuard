# 공개 전환 순서

저장소를 공개로 바꾸기 전에 하는 일이다. **이 문서의 3번부터는 되돌리기 어렵다. 하기 전에 팀장에게 묻는다.**

## 왜 이력을 다시 만드나

지금 main의 파일에는 개인 PC 계정 이름이 없다(`tools/check_public.sh`가 PR마다 확인한다). 하지만 예전 커밋에는 실행 기록과 로그 속 `/Users/<계정>` 경로가 남아 있다. 공개하면 예전 커밋도 누구나 볼 수 있으므로 이력 전체에서 지워야 한다.

커밋 번호가 전부 바뀐다. GitHub는 PR에 딸린 예전 커밋을 계속 보관하므로, 강제 푸시가 아니라 **저장소를 새로 만들어** 올린다. PR 번호는 1번부터 다시 시작한다.

정해진 것(2026-12-21): 기록 문서에 나오는 팀장 이름은 그대로 둔다. 제출 문서는 저장소에 없다.

## 순서

1. **준비 확인.** 열려 있는 PR을 모두 합치거나 닫는다. 다른 작업을 멈춘다.
2. **정리한 사본 만들기.** 원격에는 아무것도 올리지 않는다.

   ```bash
   tools/publish/rewrite-history.sh <계정 이름> ~/mg-public --author-email <GitHub noreply 주소>
   ```

   `--author-email`은 커밋 작성자 메일을 바꾼다. 공개 저장소에서는 작성자 메일이 보이므로, GitHub의 Settings > Emails에 나오는 `숫자+아이디@users.noreply.github.com` 주소를 권한다. 빼면 메일은 그대로 남는다.

   끝에 "검사 통과"가 나와야 한다. 결과는 `~/mg-public/clean.git`, 되돌릴 때 쓸 원본은 `~/mg-public/backup.git`이다.
3. **PR 기록 저장.** `gh pr list --state all --json number,title,body,url > ~/mg-public/pull-requests.json`
4. **저장소 바꾸기.** 지금 저장소 이름을 `MergeGuard-private`로 바꾸고, 같은 이름의 새 저장소를 비공개로 만든 뒤 `clean.git`의 브랜치와 태그를 올린다. main 보호를 다시 건다.
5. **새 저장소 확인.** Actions의 `ci`가 통과하는지, `tools/check_public.sh`가 통과하는지 본다. Release는 태그를 다시 올리면 새로 만들어진다.
6. **공개로 전환.** Settings > General > Change visibility.
7. **공개 뒤에 하는 것.**
   - 데모 사이트: Settings > Pages에서 Source를 GitHub Actions로, 저장소 변수 `PAGES_DEPLOY=true`
   - Homebrew: `mergeguard-dev/homebrew-tap` 저장소를 만들고 `packaging/homebrew/mergeguard.rb`를 `Formula/`에 올린다. sha256은 `packaging/homebrew/update-formula.sh`로 채운다.
   - 플러그인: `/plugin marketplace add mergeguard-dev/MergeGuard`로 실제 설치해 본다.
   - 다른 저장소에서 `uses: mergeguard-dev/MergeGuard@v<판>`으로 Action을 불러 본다.
8. **옛 저장소 지우기.** 새 저장소가 멀쩡한 것을 확인한 뒤 `MergeGuard-private`를 지운다. 각자 PC의 예전 복제본도 지우고 새로 받는다. 예전 복제본에서 푸시하면 지운 이력이 다시 올라간다.
