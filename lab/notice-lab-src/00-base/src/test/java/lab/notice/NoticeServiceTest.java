package lab.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class NoticeServiceTest {
    @Test
    void 발송_경로가_없으면_아무에게도_보내지_않는다() {
        MockSender sender = new MockSender();
        new NoticeService(List.of(), sender).publish(new Notice("N01", "CS", "장학금 안내"));
        assertEquals(List.of(), sender.deliveries());
    }
}
