package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실행 설정 화면의 "예시 입력" 목록. 입력 스키마와 같은 폴더(examples/)의 공개 예시를 그대로 내보낸다.
 * 화면은 전에 빌드 때 따로 만든 사본(fixtures)에서 이 목록을 읽었는데, 그 사본은 저장소에도 설치 묶음에도 없어
 * 새로 받은 폴더와 설치본에서는 예제의 시험할 상황이 비어 있었다. 서버가 가진 원본을 직접 준다.
 */
@RestController
@RequestMapping("/api")
class ExampleInputs {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Path dir;

    ExampleInputs(MergeGuardProperties props) {
        Path schema = Path.of(props.schema() == null ? "../examples/input.schema.json" : props.schema()).toAbsolutePath().normalize();
        this.dir = schema.getParent();
    }

    /** @return {@code [{"name": "notice-overlap", "input": {...}}]}, 이름순. 폴더가 없거나 읽지 못한 파일은 뺀다 */
    @GetMapping("/examples")
    List<Map<String, Object>> examples() {
        List<Map<String, Object>> out = new ArrayList<>();
        if (dir == null || !Files.isDirectory(dir)) {
            return out;
        }
        try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            for (Path f : files.sorted().toList()) {
                String name = f.getFileName().toString();
                if (!name.endsWith(".json") || name.contains("schema") || !Files.isRegularFile(f)) {
                    continue;
                }
                try {
                    JsonNode input = JSON.readTree(f.toFile());
                    if (input.isObject()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("name", name.substring(0, name.length() - ".json".length()));
                        m.put("input", input);
                        out.add(m);
                    }
                } catch (RuntimeException e) {
                    // JSON이 아닌 파일은 예시가 아니다
                }
            }
        } catch (IOException e) {
            return List.of();
        }
        return out;
    }
}
