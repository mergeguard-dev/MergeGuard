-- 확정 예약. 시각은 같은 날 00:00부터의 분, 시작 포함·끝 미포함.
CREATE TABLE IF NOT EXISTS booking (
    id        VARCHAR(32) PRIMARY KEY,
    room      VARCHAR(8)  NOT NULL,
    start_min INT         NOT NULL,
    end_min   INT         NOT NULL
);
