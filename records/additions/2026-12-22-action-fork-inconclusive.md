# 2026-12-22 Action: 포크 PR 알림, fail-on-inconclusive, 규칙 적용 로그, checkout·setup-java v5

- 공개 시험 저장소 mergeguard-action-sample에서 다른 저장소 호출과 포크 PR을 확인하다 나온 것들이다.
- 포크에서 온 PR: 댓글을 시도하지 않고 "GitHub이 포크 PR에는 댓글을 허락하지 않으니 결과는 Summary에 있다"는 알림을 남긴다. 전에는 권한 설정을 확인하라는 경고가 나와 원인을 잘못 짚었다.
- `fail-on-inconclusive` 입력(기본 비움): 비우면 점검을 끝내지 못했을 때 실패하고 "해당 없음"만 경고. true면 "해당 없음"도 실패(whenFile/whenText 오타로 늘 초록이 되는 것을 막는다, 통합 리뷰). false면 언제나 경고.
- 판정 보류의 이유가 "입력의 단계가 네 버전 모두에서 SKIPPED"뿐이면 `not-applicable=true`로 알리고 "이 PR에는 해당 없음, 확인 필요" 경고만 남긴다. verdict는 ERROR 그대로다. 시험 저장소의 PR 1(결제 확정 → main)이 입력의 "취소" 단계 때문에 빨갛게 끝나던 경우다.
- 규칙 파일 적용: draft-rule의 "아직 판정에 쓰이지 않습니다"를 CI 로그에서 빼고, 적용한 규칙 ID와 "저장소에 리뷰를 거쳐 들어간 규칙은 승인으로 본다"를 적는다.
- actions/checkout v5.1.0, actions/setup-java v5.7.0으로 올렸다(SHA 고정). Node 20 경고와 setup-java v4 폐기 경고가 사라진다.
- 확인: jq 식은 시험 JSON 세 개(해당 없음, 한 버전에서만 실행됨, 위반)로 맞는지 봤다. 실제 동작은 시험 저장소 PR에서 다시 본다.
