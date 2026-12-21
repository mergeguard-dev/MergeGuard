package mergeguard.booking;

/**
 * 실행 후 DB에서 읽은 확정 예약 한 건.
 *
 * @param id   예약 ID (BookingIds)
 * @param room 실습실 ID
 * @param interval 예약 구간
 */
public record BookingRecord(String id, String room, Interval interval) {
}
