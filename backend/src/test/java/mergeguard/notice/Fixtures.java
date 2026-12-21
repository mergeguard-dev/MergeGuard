package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import mergeguard.verdict.Version;

/**
 * 테스트용 수작업 관측값을 만든다.
 * M1 단계에서는 실제 네 버전 Git 실행이 없으므로 발송 기록을 사람이 정한 방식으로 조립한다.
 * 기대값은 각 테스트에 사람이 직접 적고, 이 클래스의 결과를 복사하지 않는다.
 */
final class Fixtures {
    static final String DEPT = "DEPARTMENT";
    static final String KEYWORD = "KEYWORD";

    private Fixtures() {
    }

    /** 공개 연습 입력을 파서로 읽는다. 기대값 표(README)는 읽지 않는다. */
    static ParseResult<NoticeCase> example(String fileName) {
        String dir = System.getProperty("mergeguard.examples");
        if (dir == null) {
            throw new IllegalStateException("mergeguard.examples 시스템 속성이 없다. Gradle test로 실행해야 한다");
        }
        try {
            return NoticeCaseParser.parse(Files.readString(Path.of(dir, fileName)));
        } catch (IOException e) {
            throw new IllegalStateException("연습 입력을 읽지 못했다: " + fileName, e);
        }
    }

    static NoticeCase exampleCase(String fileName) {
        ParseResult<NoticeCase> r = example(fileName);
        if (!r.ok()) {
            throw new IllegalStateException(fileName + " 파싱 실패: " + r.errors());
        }
        return r.value();
    }

    /** S{from}~S{to} 범위의 ID. 두 자리로 채운다. */
    static List<String> ids(int from, int to) {
        List<String> out = new ArrayList<>();
        for (int i = from; i <= to; i++) {
            out.add(String.format("S%02d", i));
        }
        return out;
    }

    /** 주어진 학생에게 한 번씩 보낸 기록. */
    static List<Delivery> send(String noticeId, Collection<String> students, String channel) {
        return students.stream().map(s -> new Delivery(noticeId, s, channel)).toList();
    }

    @SafeVarargs
    static List<Delivery> concat(List<Delivery>... parts) {
        List<Delivery> out = new ArrayList<>();
        for (List<Delivery> p : parts) {
            out.addAll(p);
        }
        return out;
    }

    /** 각 발송기가 제 구독자에게만 정상 발송하고, MERGED는 두 발송기를 중복 제거 없이 함께 실행한 결함 상황. */
    static Map<Version, NoticeObservation> twoSendersWithoutDedup(NoticeCase c) {
        List<Delivery> a = send(c.noticeId(), c.department(), DEPT);
        List<Delivery> b = send(c.noticeId(), c.keyword(), KEYWORD);
        return Map.of(
                Version.BASE, NoticeObservation.ok(List.of()),
                Version.A, NoticeObservation.ok(a),
                Version.B, NoticeObservation.ok(b),
                Version.MERGED, NoticeObservation.ok(concat(a, b)));
    }
}
