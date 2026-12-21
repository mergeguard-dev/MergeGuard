package lab.booking;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/** 단위 테스트용 저장소. */
class InMemoryBookingRepository implements BookingRepository {
    private final TreeMap<String, Booking> rows = new TreeMap<>();

    @Override
    public List<Booking> findByRoom(String room) {
        return rows.values().stream().filter(b -> b.room().equals(room))
                .sorted(Comparator.comparingInt(Booking::start)).toList();
    }

    @Override
    public Optional<Booking> findById(String id) {
        return Optional.ofNullable(rows.get(id));
    }

    @Override
    public List<Booking> findAll() {
        return List.copyOf(rows.values());
    }

    @Override
    public void insert(Booking b) {
        if (rows.putIfAbsent(b.id(), b) != null) {
            throw new IllegalStateException("중복 ID " + b.id());
        }
    }

    @Override
    public void updateEnd(String id, int end) {
        Booking b = rows.get(id);
        rows.put(id, new Booking(b.id(), b.room(), b.start(), end));
    }

    @Override
    public void deleteAll() {
        rows.clear();
    }
}
