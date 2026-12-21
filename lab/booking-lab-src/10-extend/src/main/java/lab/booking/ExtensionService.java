package lab.booking;

import java.util.Optional;

import org.springframework.stereotype.Service;

/** 기존 예약의 종료 시각을 늘린다. 같은 방의 다른 확정 예약과 겹치면 거절한다. */
@Service
public class ExtensionService implements BookingFeature {
    public enum Result { EXTENDED, CONFLICT, NOT_FOUND }

    private final BookingRepository repository;

    public ExtensionService(BookingRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "EXTEND";
    }

    public synchronized Result extend(String id, int minutes) {
        Optional<Booking> found = repository.findById(id);
        if (found.isEmpty()) {
            return Result.NOT_FOUND;
        }
        Booking current = found.get();
        Booking extended = new Booking(current.id(), current.room(), current.start(), current.end() + minutes);
        boolean conflict = repository.findByRoom(current.room()).stream()
                .anyMatch(other -> !other.id().equals(id) && other.overlaps(extended));
        if (conflict) {
            return Result.CONFLICT;
        }
        repository.updateEnd(id, extended.end());
        return Result.EXTENDED;
    }
}
