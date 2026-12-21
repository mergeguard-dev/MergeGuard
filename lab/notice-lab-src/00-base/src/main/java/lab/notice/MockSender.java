package lab.notice;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** 실제로 보내지 않고 기록만 남기는 모의 발송기. */
@Component
public class MockSender {
    private final List<Delivery> log = new ArrayList<>();

    public synchronized void send(String noticeId, String studentId, String channel) {
        log.add(new Delivery(noticeId, studentId, channel));
    }

    public synchronized List<Delivery> deliveries() {
        return List.copyOf(log);
    }

    public synchronized void clear() {
        log.clear();
    }
}
