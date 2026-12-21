package mergeguard.verdict;

import java.util.Objects;

/**
 * 한 버전에서 관측한 규칙 위반 하나.
 *
 * @param rule      규칙 코드 (예: NOTICE_DUPLICATE)
 * @param subjectId 영향받은 대상 ID (학생 ID, 예약 ID 등)
 * @param expected  기대값 설명
 * @param actual    관측값 설명
 */
public record Violation(String rule, String subjectId, String expected, String actual) {
    public Violation {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(subjectId, "subjectId");
    }

    /** 버전 간 비교에 쓰는 키. 규칙과 대상이 같으면 같은 위반으로 본다. */
    public Key key() {
        return new Key(rule, subjectId);
    }

    public record Key(String rule, String subjectId) implements Comparable<Key> {
        @Override
        public int compareTo(Key o) {
            int c = rule.compareTo(o.rule);
            return c != 0 ? c : subjectId.compareTo(o.subjectId);
        }

        @Override
        public String toString() {
            return rule + "/" + subjectId;
        }
    }
}
