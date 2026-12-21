package lab.booking;

import org.springframework.stereotype.Service;

/** 신규 예약을 접수한다. 접수할 때마다 DB에서 같은 방 예약을 읽어 겹치면 거절한다. */
@Service
public class ReservationService implements BookingFeature {
    private final BookingRepository repository;

    public ReservationService(BookingRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "BOOK";
    }

    /** @return 접수했으면 true, 겹쳐서 거절했으면 false */
    public synchronized boolean book(Booking request) {
        boolean conflict = repository.findByRoom(request.room()).stream().anyMatch(b -> b.overlaps(request));
        if (conflict) {
            return false;
        }
        repository.insert(request);
        return true;
    }
}
