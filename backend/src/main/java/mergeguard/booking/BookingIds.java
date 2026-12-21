package mergeguard.booking;

/** 관측 기록에서 쓰는 예약 ID. */
public final class BookingIds {
    /** 처음부터 있던 예약. 연장 대상. */
    public static final String EXISTING = "EXISTING";
    /** BOOK 요청으로 생기는 예약. */
    public static final String NEW = "NEW";

    private BookingIds() {
    }
}
