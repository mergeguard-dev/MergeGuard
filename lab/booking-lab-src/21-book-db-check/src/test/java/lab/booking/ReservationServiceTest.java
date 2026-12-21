package lab.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservationServiceTest {
    private final InMemoryBookingRepository repo = new InMemoryBookingRepository();
    private final ReservationService service = new ReservationService(repo);

    @BeforeEach
    void 초기화() {
        repo.insert(new Booking("EXISTING", "R01", 540, 600));
    }

    @Test
    void 맞닿은_시간은_접수한다() {
        assertTrue(service.book(new Booking("NEW", "R01", 600, 660)));
        assertEquals(2, repo.findAll().size());
    }

    @Test
    void 겹치면_거절하고_저장하지_않는다() {
        assertFalse(service.book(new Booking("NEW", "R01", 590, 660)));
        assertEquals(1, repo.findAll().size());
    }
}
