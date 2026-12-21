package lab.booking;

import org.springframework.stereotype.Service;

/**
 * 신규 예약을 접수한다. 겹침 검사는 DB의 현재 예약으로 한다.
 * 메모리 예약표는 연장 기능이 바꾼 종료 시각을 모르므로 검사에 쓰지 않는다.
 */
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
