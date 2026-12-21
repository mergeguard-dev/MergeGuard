package lab.booking;

/** 기능 브랜치가 추가하는 예약 기능. 관측 인터페이스가 켜진 기능 이름을 보고한다. */
public interface BookingFeature {
    /** EXTEND(종료 연장) 또는 BOOK(신규 예약 접수). */
    String name();
}
