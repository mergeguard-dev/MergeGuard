package mergeguard.inputgen;

import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import mergeguard.booking.BookingCase;
import mergeguard.booking.BookingCaseParser;
import mergeguard.notice.NoticeCase;
import mergeguard.notice.NoticeCaseParser;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;

/** 입력 도메인. 검증은 backend의 파서(스키마 + examples/README.md 추가 검사)를 그대로 쓴다. */
public enum Domain implements InputKind {
    NOTICE("notice"),
    BOOKING("booking");

    private final String id;

    Domain(String id) {
        this.id = id;
    }

    @Override
    public String id() {
        return id;
    }

    public static Domain of(String s) {
        return valueOf(s.trim().toUpperCase(Locale.ROOT));
    }

    /** 검사 결과. 통과하면 errors가 비고 key는 caseId를 뺀 내용 비교용 정규형이다. */
    public record Check(String caseId, String key, List<String> errors) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    @Override
    public String random(int k, long seed) {
        return RandomInputGenerator.generate(this, k, seed);
    }

    @Override
    public String randomVersion() {
        return RandomInputGenerator.VERSION;
    }

    @Override
    public Check check(JsonNode element, String json) {
        JsonNode d = element.get("domain");
        String got = d != null && d.isString() ? d.asString() : String.valueOf(d);
        if (!id.equals(got)) {
            return new Check(null, null, List.of("domain: " + id + "여야 한다 (받은 값 " + got + ")"));
        }
        return switch (this) {
            case NOTICE -> {
                ParseResult<NoticeCase> r = NoticeCaseParser.parse(json);
                if (!r.ok()) {
                    yield new Check(null, null, r.errors());
                }
                NoticeCase c = r.value();
                yield new Check(c.caseId(), "notice|" + c.noticeId() + "|" + new TreeSet<>(c.students()) + "|"
                        + new TreeSet<>(c.department()) + "|" + new TreeSet<>(c.keyword()), List.of());
            }
            case BOOKING -> {
                ParseResult<BookingCase> r = BookingCaseParser.parse(json);
                if (!r.ok()) {
                    yield new Check(null, null, r.errors());
                }
                BookingCase c = r.value();
                yield new Check(c.caseId(), "booking|" + c.room() + "|" + c.existing().start() + "-" + c.existing().end()
                        + "|" + c.extendMinutes() + "|" + c.newBooking().start() + "-" + c.newBooking().end() + "|"
                        + c.order(), List.of());
            }
        };
    }
}
