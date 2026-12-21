package lab.notice;

import java.util.Collection;

import org.springframework.stereotype.Component;

/** 공지 제목에 구독 키워드가 들어 있으면 그 학생에게 보낸다. */
@Component
public class KeywordChannel implements NoticeChannel {
    private final SubscriptionStore subscriptions;

    public KeywordChannel(SubscriptionStore subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public String name() {
        return "KEYWORD";
    }

    @Override
    public Collection<String> recipients(Notice notice) {
        return subscriptions.keywordSubscribers(notice.title(), notice.department());
    }
}
