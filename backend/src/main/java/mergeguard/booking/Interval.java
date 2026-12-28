package mergeguard.booking;

/**
 * 같은 날 00:00부터의 분 단위 시간 구간. 시작 포함, 끝 미포함.
 */
public record Interval(int start, int end) {

    /** 더 늦은 시작이 더 이른 종료보다 앞서면 겹친다. 맞닿는 구간은 겹치지 않는다. */
    public boolean overlaps(Interval other) {
        return Math.max(start, other.start) < Math.min(end, other.end);
    }

    /** 겹치는 분. 겹치지 않으면 0. */
    public int overlapMinutes(Interval other) {
        return Math.max(0, Math.min(end, other.end) - Math.max(start, other.start));
    }

    @Override
    public String toString() {
        return hhmm(start) + "~" + hhmm(end);
    }

    private static String hhmm(int m) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", m / 60, m % 60);
    }
}
