package lab.booking;

import java.util.List;
import java.util.Optional;

/** 확정 예약 저장소. 실행 앱은 내장 DB 구현을, 단위 테스트는 메모리 구현을 쓴다. */
public interface BookingRepository {
    List<Booking> findByRoom(String room);

    Optional<Booking> findById(String id);

    List<Booking> findAll();

    void insert(Booking booking);

    void updateEnd(String id, int end);

    void deleteAll();
}
