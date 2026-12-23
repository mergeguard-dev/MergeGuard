package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 승인과 거절(규칙, 연결 파일 초안, AI 제안)을 사람이 한 것으로 받기 위한 표.
 *
 * <p>사람이 승인하는 길은 둘이다. 이 서버의 화면(같은 출처의 Origin)과, 사람이 연 터미널의 {@code mergeguard approve}다.
 * 터미널은 브라우저가 아니라 Origin이 없으므로, 서버가 켤 때마다 새로 만든 무작위 값을 작업 폴더의 파일에 두고
 * 터미널 명령이 그 파일을 읽어 {@value #HEADER} 헤더로 보낸다. 그 밖에 Origin이 없는 요청(MCP로 이어진 AI, 스크립트)은 거절한다.
 *
 * <p>한계: 이 파일은 사용자 권한으로 읽을 수 있다(POSIX에서는 소유자만, 0600). 사용자의 파일을 읽을 수 있는 이 PC의 프로그램은
 * 이 값도 읽을 수 있으므로, 이것은 실수나 AI 도구가 승인을 건너뛰는 것을 막는 턱이지 격리가 아니다.
 * MCP 도구는 이 값을 보내지 않고, 어떤 API 응답에도 이 값을 싣지 않는다.
 */
@Component
class ApprovalToken {
    static final String HEADER = "X-MergeGuard-Approval";
    static final String FILE = "approval-token";
    static final String CODE = "APPROVAL_NOT_FROM_PERSON";

    private final Path file;
    private final byte[] token;

    @Autowired
    ApprovalToken(MergeGuardProperties props) {
        this(Path.of(props.dataDir() == null ? "data" : props.dataDir()));
    }

    ApprovalToken(Path dataDir) {
        this.file = fileIn(dataDir);
        byte[] raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        this.token = value.getBytes(StandardCharsets.US_ASCII);
        try {
            write(file, value);
        } catch (IOException e) {
            throw new UncheckedIOException("승인용 파일을 쓰지 못했습니다: " + file, e);
        }
    }

    static Path fileIn(Path dataDir) {
        return dataDir.toAbsolutePath().normalize().resolve(FILE);
    }

    /** 소유자만 읽고 쓰는 파일로 만든 뒤 내용을 넣고 바꿔 끼운다. 다른 사용자가 읽을 틈을 두지 않는다. */
    private static void write(Path file, String value) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(FILE + ".tmp");
        Files.deleteIfExists(tmp);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            // Windows: 사용자 폴더(~/.mergeguard) 아래라 기본 권한이 그 사용자로 한정된다
            Files.createFile(tmp);
        }
        Files.writeString(tmp, value, StandardCharsets.US_ASCII);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * 승인·거절 요청이 사람에게서 왔는지 본다. 표가 맞으면 터미널, 아니면 이 서버의 화면에서 온 것이어야 한다.
     * 다른 사이트는 {@link SameOrigin}이 FORBIDDEN_ORIGIN으로, Origin도 표도 없는 요청은 {@value #CODE}로 거절한다.
     */
    void require(HttpServletRequest req, SameOrigin origin) {
        if (matches(req)) {
            return;
        }
        if (req.getHeader("Origin") == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, CODE, "승인과 거절은 MergeGuard 화면이나 사람이 연 터미널(mergeguard approve)에서만 할 수 있습니다");
        }
        origin.screenOnly(req);
    }

    /** 이 서버의 작업 폴더를 읽을 수 있는 터미널 명령이 보낸 요청인가 */
    boolean matches(HttpServletRequest req) {
        String sent = req.getHeader(HEADER);
        return sent != null && MessageDigest.isEqual(token, sent.strip().getBytes(StandardCharsets.US_ASCII));
    }

    /** 터미널 명령이 읽는 값. 파일이 없거나 읽지 못하면 null(서버가 꺼져 있거나 다른 작업 폴더). */
    static String read(Path dataDir) {
        try {
            return Files.readString(fileIn(dataDir), StandardCharsets.US_ASCII).strip();
        } catch (IOException e) {
            return null;
        }
    }
}
