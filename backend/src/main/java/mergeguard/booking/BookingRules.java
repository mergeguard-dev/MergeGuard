package mergeguard.booking;

/** 실습실 예약 규칙 코드. */
public final class BookingRules {
    /** 같은 방의 확정 예약 두 건이 겹침. 대상 ID는 "EXISTING+NEW"처럼 정렬해 잇는다. */
    public static final String OVERLAP = "BOOKING_OVERLAP";
    /** 요청 응답이 기대와 다름 (수락·거절·건너뜀). 대상 ID는 요청 종류. */
    public static final String RESPONSE = "BOOKING_RESPONSE";
    /** 최종 예약 상태가 기대와 다름 (없음·남음·구간 다름). 대상 ID는 예약 ID. */
    public static final String STATE = "BOOKING_STATE";

    private BookingRules() {
    }
}
