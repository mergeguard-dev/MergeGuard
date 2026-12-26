---
name: rules
description: 자연어 요구사항을 MergeGuard 판정 규칙 초안으로 바꾼다. "결제 금액은 음수가 되면 안 돼" 같은 요구사항을 검사 규칙으로 만들어 달라고 하거나, 승인된 규칙이 없다는 오류가 났을 때 쓴다.
argument-hint: "[프로젝트 ID] [요구사항]"
allowed-tools: mcp__plugin_mergeguard_mergeguard__list_projects mcp__plugin_mergeguard_mergeguard__draft_rules
---

# 요구사항을 규칙 초안으로

받은 값: $ARGUMENTS

1. list_projects로 프로젝트와 observe 표, 입력 형식을 본다. 요구사항이 없으면 사용자에게 묻는다. 코드에서 지금 동작을 보고 요구사항을 지어내지 않는다. 지금 코드가 틀렸을 수 있기 때문이다.
2. 요구사항 하나를 규칙 하나로 바꾼다. requirement에는 사용자가 한 말을 그대로 적는다. 규칙 종류는 draft_rules 도구 설명에 있다. "누구든 이 요청을 할 수 있어야 한다"처럼 저장된 값이 아니라 요청의 성공을 말하는 요구사항은 `succeeds`로 쓴다. "결제된 주문만", "취소되지 않은 예약만"처럼 일부 행에 대한 요구사항은 그 규칙에 `where`를 붙인다. "상품별 주문 수량의 합은 그 상품의 재고를 넘지 않는다"처럼 한 표의 합계를 다른 표의 값과 견주는 요구사항은 `compare`로 쓴다. 표현할 수 없는 요구사항이면 억지로 맞추지 말고 무엇이 안 되는지 알린다.
3. draft_rules로 낸다. refused면 reasons를 보고 고친다.
4. 사용자에게 요구사항과 서버가 돌려준 readable 문장을 나란히 보여 준다. 뜻이 달라진 곳, 빠진 경우(같음 포함 여부, 빈 값)를 짚는다.
5. 승인 방법을 알리고 멈춘다. 승인은 사람만 한다. 대신 호출하지 않는다.

```
mergeguard approve-rule <프로젝트 ID> <규칙 ID>
```

공지와 예약 예제 프로젝트는 규칙이 고정되어 있어 초안을 받지 않는다(RULES_FIXED).
