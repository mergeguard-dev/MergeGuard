package lab.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** 연장과 신규 접수를 함께 쓸 때: 연장된 종료 시각과 겹치는 접수는 거절한다. */
class MergedBookingTest {
    @Test
    void 연장된_종료_시각과_겹치는_접수는_거절한다() {
        InMemoryBookingRepository repo = new InMemoryBookingRepository();
        repo.insert(new Booking("EXISTING", "R01", 540, 600));
        ExtensionService extension = new ExtensionService(repo);
        ReservationService reservation = new ReservationService(repo);

        assertEquals(ExtensionService.Result.EXTENDED, extension.extend("EXISTING", 10));
        assertFalse(reservation.book(new Booking("NEW", "R01", 600, 660)));
        assertEquals(1, repo.findAll().size());
    }
}
