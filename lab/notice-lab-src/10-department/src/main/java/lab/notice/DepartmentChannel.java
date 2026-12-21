package lab.notice;

import java.util.Collection;

import org.springframework.stereotype.Component;

/** 공지의 학과를 구독한 학생에게 보낸다. */
@Component
public class DepartmentChannel implements NoticeChannel {
    private final SubscriptionStore subscriptions;

    public DepartmentChannel(SubscriptionStore subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public String name() {
        return "DEPARTMENT";
    }

    @Override
    public Collection<String> recipients(Notice notice) {
        return subscriptions.departmentSubscribers(notice.department());
    }
}
