package mergeguard.verdict;

import java.util.List;

/** 입력 파싱 결과. 성공이면 value가 있고 errors가 비어 있다. */
public record ParseResult<T>(T value, List<String> errors) {
    public boolean ok() {
        return value != null && errors.isEmpty();
    }
}
