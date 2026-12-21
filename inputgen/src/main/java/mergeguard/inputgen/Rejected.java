package mergeguard.inputgen;

import java.util.List;

/** 실행하지 않은 원소. duplicateOf는 같은 내용을 먼저 가진 원소의 위치(1부터). */
public record Rejected(int index, RejectReason reason, List<String> errors, Integer duplicateOf) {
}
