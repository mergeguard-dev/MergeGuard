package lab.booking;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BookingTest {
    @Test
    void 맞닿은_예약은_겹치지_않는다() {
        assertFalse(new Booking("a", "R01", 540, 600).overlaps(new Booking("b", "R01", 600, 660)));
    }

    @Test
    void 일부가_겹치면_겹친다() {
        assertTrue(new Booking("a", "R01", 540, 610).overlaps(new Booking("b", "R01", 600, 660)));
    }

    @Test
    void 다른_방이면_겹치지_않는다() {
        assertFalse(new Booking("a", "R01", 540, 610).overlaps(new Booking("b", "R02", 600, 660)));
    }
}
