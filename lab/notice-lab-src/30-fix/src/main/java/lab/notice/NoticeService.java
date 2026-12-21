package lab.notice;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * 공지를 발행하면 모든 발송 경로의 수신자를 모은 뒤 학생마다 한 번만 보낸다.
 * 여러 경로에 걸린 학생은 이름순으로 먼저 오는 경로로 기록한다.
 */
@Service
public class NoticeService {
    private final List<NoticeChannel> channels;
    private final MockSender sender;

    public NoticeService(List<NoticeChannel> channels, MockSender sender) {
        this.channels = channels.stream().sorted(Comparator.comparing(NoticeChannel::name)).toList();
        this.sender = sender;
    }

    public void publish(Notice notice) {
        Map<String, String> channelByStudent = new LinkedHashMap<>();
        for (NoticeChannel channel : channels) {
            for (String studentId : channel.recipients(notice)) {
                channelByStudent.putIfAbsent(studentId, channel.name());
            }
        }
        channelByStudent.forEach((studentId, channel) -> sender.send(notice.id(), studentId, channel));
    }

    public List<String> channelNames() {
        return channels.stream().map(NoticeChannel::name).toList();
    }
}
