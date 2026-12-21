package lab.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class KeywordChannelTest {
    @Test
    void 제목에_키워드가_있으면_구독자에게_한_번씩_보낸다() {
        SubscriptionStore store = new SubscriptionStore();
        store.subscribeKeyword("S01", "장학");
        store.subscribeKeyword("S02", "장학");
        store.subscribeKeyword("S03", "취업");
        MockSender sender = new MockSender();

        new NoticeService(List.of(new KeywordChannel(store)), sender)
                .publish(new Notice("N01", "CS", "2027학년도 장학금 신청 안내"));

        assertEquals(List.of(
                new Delivery("N01", "S01", "KEYWORD"),
                new Delivery("N01", "S02", "KEYWORD")), sender.deliveries());
    }
}
