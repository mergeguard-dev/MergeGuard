package lab.booking;

import org.springframework.stereotype.Service;

/** 신규 예약을 접수한다. 같은 방 예약표와 겹치면 거절한다. */
@Service
public class ReservationService implements BookingFeature {
    private final BookingRepository repository;
    private final RoomSchedule schedule;

    public ReservationService(BookingRepository repository, RoomSchedule schedule) {
        this.repository = repository;
        this.schedule = schedule;
    }

    @Override
    public String name() {
        return "BOOK";
    }

    /** @return 접수했으면 true, 겹쳐서 거절했으면 false */
    public synchronized boolean book(Booking request) {
        boolean conflict = schedule.of(request.room()).stream().anyMatch(b -> b.overlaps(request));
        if (conflict) {
            return false;
        }
        repository.insert(request);
        schedule.add(request);
        return true;
    }
}
