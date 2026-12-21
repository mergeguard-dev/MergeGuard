package mergeguard.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IntervalTest {

    @Test
    @DisplayName("09:00~10:10과 10:00~11:00은 10분 겹친다")
    void tenMinuteOverlap() {
        Interval a = new Interval(540, 610);
        Interval b = new Interval(600, 660);
        assertTrue(a.overlaps(b));
        assertTrue(b.overlaps(a), "겹침은 대칭이어야 한다");
        assertEquals(10, a.overlapMinutes(b));
    }

    @Test
    @DisplayName("끝 미포함: 09:00~10:10과 10:10~11:00은 맞닿을 뿐 겹치지 않는다")
    void touchingDoesNotOverlap() {
        Interval a = new Interval(540, 610);
        Interval b = new Interval(610, 660);
        assertFalse(a.overlaps(b));
        assertFalse(b.overlaps(a));
        assertEquals(0, a.overlapMinutes(b));
    }

    @Test
    @DisplayName("한쪽이 다른 쪽을 포함해도 겹친다")
    void containment() {
        assertTrue(new Interval(60, 300).overlaps(new Interval(120, 180)));
        assertEquals(60, new Interval(60, 300).overlapMinutes(new Interval(120, 180)));
    }

    @Test
    @DisplayName("표시는 HH:MM~HH:MM")
    void display() {
        assertEquals("09:00~10:10", new Interval(540, 610).toString());
    }
}
