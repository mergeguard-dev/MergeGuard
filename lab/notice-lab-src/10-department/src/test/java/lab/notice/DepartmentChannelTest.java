package lab.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class DepartmentChannelTest {
    @Test
    void 학과_구독자에게_한_번씩_보낸다() {
        SubscriptionStore store = new SubscriptionStore();
        store.subscribeDepartment("S01", "CS");
        store.subscribeDepartment("S02", "CS");
        store.subscribeDepartment("S03", "EE");
        MockSender sender = new MockSender();

        new NoticeService(List.of(new DepartmentChannel(store)), sender)
                .publish(new Notice("N01", "CS", "기말고사 일정"));

        assertEquals(List.of(
                new Delivery("N01", "S01", "DEPARTMENT"),
                new Delivery("N01", "S02", "DEPARTMENT")), sender.deliveries());
    }
}
