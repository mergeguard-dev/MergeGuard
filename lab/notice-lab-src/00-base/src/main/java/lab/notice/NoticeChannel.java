package lab.notice;

import java.util.Collection;

/** 공지를 받을 학생을 고르는 발송 경로. 기능 브랜치가 구현체를 하나씩 추가한다. */
public interface NoticeChannel {
    String name();

    Collection<String> recipients(Notice notice);
}
