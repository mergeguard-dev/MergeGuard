package lab.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class NoticeServiceDedupTest {
    @Test
    void 두_경로에_모두_걸린_학생도_한_번만_받는다() {
        SubscriptionStore store = new SubscriptionStore();
        store.subscribeDepartment("S01", "CS");
        store.subscribeDepartment("S02", "CS");
        store.subscribeKeyword("S02", "장학");
        store.subscribeKeyword("S03", "장학");
        MockSender sender = new MockSender();

        new NoticeService(List.of(new KeywordChannel(store), new DepartmentChannel(store)), sender)
                .publish(new Notice("N01", "CS", "장학금 안내"));

        assertEquals(List.of(
                new Delivery("N01", "S01", "DEPARTMENT"),
                new Delivery("N01", "S02", "DEPARTMENT"),
                new Delivery("N01", "S03", "KEYWORD")), sender.deliveries());
    }
}
