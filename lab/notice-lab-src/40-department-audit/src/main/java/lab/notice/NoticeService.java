package lab.notice;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

/** 공지를 발행하면 등록된 모든 발송 경로에 대해 수신자에게 보낸다. */
@Service
public class NoticeService {
    private final List<NoticeChannel> channels;
    private final MockSender sender;

    public NoticeService(List<NoticeChannel> channels, MockSender sender) {
        this.channels = channels.stream().sorted(Comparator.comparing(NoticeChannel::name)).toList();
        this.sender = sender;
    }

    public void publish(Notice notice) {
        for (NoticeChannel channel : channels) {
            for (String studentId : channel.recipients(notice)) {
                sender.send(notice.id(), studentId, channel.name()); // 발송 감사 로그 대상
            }
        }
    }

    public List<String> channelNames() {
        return channels.stream().map(NoticeChannel::name).toList();
    }
}
