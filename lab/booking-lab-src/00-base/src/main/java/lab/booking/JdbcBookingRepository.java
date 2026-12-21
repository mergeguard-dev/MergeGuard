package lab.booking;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBookingRepository implements BookingRepository {
    private static final RowMapper<Booking> ROW = (rs, n) -> new Booking(rs.getString("id"), rs.getString("room"),
            rs.getInt("start_min"), rs.getInt("end_min"));

    private final JdbcTemplate jdbc;

    public JdbcBookingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Booking> findByRoom(String room) {
        return jdbc.query("SELECT * FROM booking WHERE room = ? ORDER BY start_min, id", ROW, room);
    }

    @Override
    public Optional<Booking> findById(String id) {
        return jdbc.query("SELECT * FROM booking WHERE id = ?", ROW, id).stream().findFirst();
    }

    @Override
    public List<Booking> findAll() {
        return jdbc.query("SELECT * FROM booking ORDER BY id", ROW);
    }

    @Override
    public void insert(Booking b) {
        jdbc.update("INSERT INTO booking (id, room, start_min, end_min) VALUES (?, ?, ?, ?)", b.id(), b.room(),
                b.start(), b.end());
    }

    @Override
    public void updateEnd(String id, int end) {
        jdbc.update("UPDATE booking SET end_min = ? WHERE id = ?", end, id);
    }

    @Override
    public void deleteAll() {
        jdbc.update("DELETE FROM booking");
    }
}
