package mergeguard.server;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml의 mergeguard.* 설정. 상대 경로는 서버 작업 폴더(server/) 기준.
 *
 * @param runnerCommand runner 설치본 실행 파일
 * @param isolation     docker 또는 process
 * @param dataDir       서버 실행 기록 폴더
 * @param runTimeout    실행 한 건의 제한 시간
 * @param schema        입력 스키마(examples/input.schema.json)
 * @param projects      등록된 실험 저장소. 이 목록 밖의 저장소는 실행하지 않는다
 * @param projectsDir   mergeguard register로 등록한 프로젝트 폴더(project.json, adapter.json, rules.json)
 * @param webDir        빌드한 화면 폴더(기본 ../web/dist). index.html이 있으면 서버가 같은 주소에서 화면도 내보낸다
 */
@ConfigurationProperties("mergeguard")
public record MergeGuardProperties(String runnerCommand, String isolation, String dataDir, Duration runTimeout,
        String schema, List<String> corsOrigins, List<Project> projects, String projectsDir, String webDir) {

    public MergeGuardProperties {
        isolation = isolation == null ? "docker" : isolation;
        runTimeout = runTimeout == null ? Duration.ofMinutes(20) : runTimeout;
        corsOrigins = corsOrigins == null ? List.of() : List.copyOf(corsOrigins);
        projects = projects == null ? List.of() : List.copyOf(projects);
    }

    /** @param pair 화면이 처음 골라 둘 브랜치 두 개(A, B). 없으면 서버가 고른다 */
    public record Project(String id, String domain, String title, String repo, List<String> pair) {
    }
}
