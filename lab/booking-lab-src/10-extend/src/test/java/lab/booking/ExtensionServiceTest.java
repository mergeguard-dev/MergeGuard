package lab.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExtensionServiceTest {
    private final InMemoryBookingRepository repo = new InMemoryBookingRepository();
    private final ExtensionService service = new ExtensionService(repo);

    @Test
    void 비어_있는_시간으로_연장한다() {
        repo.insert(new Booking("EXISTING", "R01", 540, 600));
        assertEquals(ExtensionService.Result.EXTENDED, service.extend("EXISTING", 10));
        assertEquals(610, repo.findById("EXISTING").orElseThrow().end());
    }

    @Test
    void 다음_예약과_겹치면_거절하고_그대로_둔다() {
        repo.insert(new Booking("EXISTING", "R01", 540, 600));
        repo.insert(new Booking("NEXT", "R01", 600, 660));
        assertEquals(ExtensionService.Result.CONFLICT, service.extend("EXISTING", 10));
        assertEquals(600, repo.findById("EXISTING").orElseThrow().end());
    }
}
