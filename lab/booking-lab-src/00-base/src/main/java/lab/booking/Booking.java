package lab.booking;

/** 확정 예약 한 건. 시각은 같은 날 00:00부터의 분, 시작 포함·끝 미포함. */
public record Booking(String id, String room, int start, int end) {

    /** 같은 방이고, 더 늦은 시작이 더 이른 종료보다 앞서면 겹친다. 맞닿으면 겹치지 않는다. */
    public boolean overlaps(Booking other) {
        return room.equals(other.room) && Math.max(start, other.start) < Math.min(end, other.end);
    }
}
