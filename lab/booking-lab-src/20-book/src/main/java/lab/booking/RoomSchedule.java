package lab.booking;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 방별 예약표를 메모리에 올려 두고 접수 때마다 DB를 다시 읽지 않는다.
 * 초기화 이벤트에서 DB를 읽어 채우고, 이후에는 접수한 예약만 덧붙인다.
 */
@Component
public class RoomSchedule {
    private final BookingRepository repository;
    private final Map<String, List<Booking>> byRoom = new HashMap<>();

    public RoomSchedule(BookingRepository repository) {
        this.repository = repository;
    }

    @EventListener(LabResetEvent.class)
    public synchronized void reload() {
        byRoom.clear();
        for (Booking b : repository.findAll()) {
            byRoom.computeIfAbsent(b.room(), r -> new ArrayList<>()).add(b);
        }
    }

    public synchronized List<Booking> of(String room) {
        return List.copyOf(byRoom.getOrDefault(room, List.of()));
    }

    public synchronized void add(Booking b) {
        byRoom.computeIfAbsent(b.room(), r -> new ArrayList<>()).add(b);
    }
}
