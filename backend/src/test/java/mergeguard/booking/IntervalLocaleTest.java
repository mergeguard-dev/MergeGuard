package mergeguard.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.Test;

/** 구간을 글자로 적을 때 PC의 언어 설정을 타지 않는지. 아랍어나 페르시아어 설정에서는 %d가 그 언어의 숫자를 쓴다. */
class IntervalLocaleTest {
    @Test
    void 시각은_어느_언어_설정에서도_같은_숫자로_적는다() {
        Locale before = Locale.getDefault();
        try {
            for (String tag : new String[] {"ar-SA", "fa-IR", "tr-TR", "ko-KR"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                assertEquals("09:05~10:00", new Interval(545, 600).toString(), tag);
            }
        } finally {
            Locale.setDefault(before);
        }
    }
}
