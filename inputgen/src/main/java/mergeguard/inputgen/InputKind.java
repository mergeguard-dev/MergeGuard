package mergeguard.inputgen;

import tools.jackson.databind.JsonNode;

/**
 * 입력의 종류. 공지·예약(Domain)과 연결 파일로 등록한 프로젝트(AdapterKind)가 같은 가져오기 검사와 일괄 실행을 쓰게 한다.
 */
public interface InputKind {

    /** 입력의 domain 값: notice, booking, custom */
    String id();

    /** 입력 하나를 검사한다. 통과하면 errors가 비고 key는 caseId를 뺀 내용 비교용 정규형이다. */
    Domain.Check check(JsonNode element, String json);

    /** 고정 시드 무작위 입력 K개(JSON 배열 하나). 같은 시드면 같은 결과다. */
    String random(int k, long seed);

    /** runs.csv의 prompt_version과 notes에 남기는 무작위 생성기 이름 */
    String randomVersion();
}
