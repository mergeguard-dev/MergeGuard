package mergeguard.server;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * 화면이나 터미널에서 만든 연결 파일과 승인한 규칙을, GitHub Action이 읽는 저장소 파일로 내보낸다.
 * Action은 저장소의 mergeguard/adapter.json과 mergeguard/rules.json을 읽는데, 이 PC의 등록 폴더에 있는 규칙 파일은
 * 초안과 결정 기록이 함께 들어 있어 모양이 다르다. 여기서는 사람이 승인한 규칙만 {requirement, rule} 배열로 옮긴다.
 */
final class CiExport {
    static final String ADAPTER = "mergeguard/adapter.json";
    static final String RULES = "mergeguard/rules.json";
    static final String WORKFLOW = ".github/workflows/mergeguard.yml";
    private static final JsonMapper PRETTY = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final Pattern RELEASE = Pattern.compile("^(\\d+\\.\\d+\\.\\d+)");

    /** 저장소에 둘 파일 하나. path는 저장소 최상위에서 본 경로. */
    record ExportFile(String path, String content) {
    }

    /** @param pending 아직 승인하지 않아 내보내지 않은 규칙 초안의 수 */
    record Bundle(List<ExportFile> files, int approved, int pending) {
    }

    private CiExport() {
    }

    /**
     * @param version 이 서버의 판(예 0.11.0). 워크플로 예시의 uses에 고정할 태그를 정한다. 릴리스한 판이 아니면(dev) main
     * @throws ApiException 연결 파일이 점검에 쓸 수 없는 상태이거나 승인한 규칙이 없으면 EXPORT_NOT_READY
     */
    static Bundle build(CustomProjects custom, ProjectRegistry.Project p, String version) {
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "EXPORT_NOT_READY", "이 프로젝트는 연결 파일과 규칙이 판정 모듈에 고정되어 있어 내보낼 것이 없습니다");
        }
        List<String> why = new ArrayList<>();
        String adapter = custom.adapterText(p);
        String block = custom.adapterBlock(p);
        if (adapter == null) {
            why.add("연결 파일이 없습니다");
        } else if (block != null) {
            why.add(block);
        } else {
            why.addAll(custom.adapter(p).errors());
        }
        ArrayNode out = PRETTY.createArrayNode();
        int pending = 0;
        boolean judging = false;
        for (JsonNode r : custom.rules(p).path("rules")) {
            String status = r.path("decision").path("status").asString("");
            if (status.equals("adopted")) {
                out.addObject().put("requirement", r.path("requirement").asString("")).set("rule", r.path("rule"));
                judging |= CustomProjects.judges(r.path("rule"));
            } else if (status.equals("pending")) {
                pending++;
            }
        }
        if (!judging) {
            why.add("승인한 규칙이 없습니다" + (pending > 0 ? " (승인을 기다리는 초안 " + pending + "개). CI는 승인한 규칙만 받습니다" : ""));
        }
        if (!why.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "EXPORT_NOT_READY", "아직 CI용 파일을 만들 수 없습니다", why);
        }
        List<ExportFile> files = new ArrayList<>(List.of(
                new ExportFile(ADAPTER, adapter), // 글자 그대로. 저장소에 이미 같은 파일이 있으면 "같음"으로 나와야 한다
                new ExportFile(RULES, PRETTY.writeValueAsString(out) + "\n")));
        // 저장한 상황(등록 폴더의 inputs/). Action은 이 폴더가 있으면 그 안의 입력을 모두 돌린다
        for (SavedInputs.Saved s : new SavedInputs(p.dir()).list(p)) {
            files.add(new ExportFile(SavedInputs.REPO_DIR + "/" + s.name() + ".json", SavedInputs.text(s)));
        }
        files.add(new ExportFile(WORKFLOW, workflow(version)));
        return new Bundle(List.copyOf(files), out.size(), pending);
    }

    /** PR마다 점검하는 워크플로. 릴리스한 판이면 그 태그로 고정한다. */
    static String workflow(String version) {
        Matcher m = RELEASE.matcher(version == null ? "" : version);
        String ref = m.find() ? "v" + m.group(1) : "main";
        return """
                # MergeGuard: PR의 브랜치와 합칠 대상 브랜치를 합쳤을 때만 깨지는 규칙이 있는지 점검한다.
                # 설명: https://github.com/mergeguard-dev/MergeGuard/blob/main/docs/GITHUB-ACTION.md
                name: mergeguard
                on:
                  pull_request:
                  merge_group:   # 병합 큐를 쓰면 큐에서도 돈다. 앞에 줄 선 PR과 합쳐야만 깨지는 경우를 잡는다. 큐가 없으면 아무 일도 없다

                permissions:
                  contents: read
                  pull-requests: write   # 결과 요약을 PR 댓글로 남긴다. 필요 없으면 빼고 아래에 comment: "false"

                jobs:
                  check:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v5
                        with:
                          fetch-depth: 0   # 갈라지기 전 커밋을 찾으려면 전체 이력이 필요하다
                      - uses: mergeguard-dev/MergeGuard@%s
                        with:
                          language: ko
                """.formatted(ref);
    }

    /**
     * mergeguard export &lt;id&gt; [저장소 폴더] [--workflow] [--force]
     * 받아 온 저장소(화면의 GitHub 불러오기)는 MergeGuard가 바꾸지 않는다. 그때는 사용자가 따로 복제한 폴더를 적어야 한다.
     */
    static int cli(Path projectsDir, Path cwd, String[] args, PrintStream out) throws IOException {
        List<String> pos = new ArrayList<>();
        boolean withWorkflow = false;
        boolean force = false;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--workflow" -> withWorkflow = true;
                case "--force" -> force = true;
                default -> pos.add(args[i]);
            }
        }
        if (pos.isEmpty() || pos.size() > 2 || pos.stream().anyMatch(x -> x.startsWith("--"))) {
            out.println("사용법: mergeguard export <프로젝트 ID> [저장소 폴더] [--workflow] [--force]");
            out.println("  연결 파일과 승인한 규칙을 GitHub Action이 읽는 " + ADAPTER + ", " + RULES + " 로 씁니다");
            out.println("  폴더를 빼면 등록한 저장소 폴더. --workflow 는 " + WORKFLOW + " 예시도 만듭니다(있으면 두고 넘어감)");
            out.println("  이미 있는 파일과 내용이 다르면 쓰지 않습니다. 덮어쓰려면 --force");
            return 64;
        }
        ProjectRegistry.Project p = new ProjectRegistry(List.of(), projectsDir).find(pos.get(0)).orElse(null);
        if (p == null) {
            out.println("등록되지 않은 프로젝트: " + pos.get(0));
            return 1;
        }
        Path repo;
        if (pos.size() == 2) {
            repo = cwd.resolve(pos.get(1)).normalize();
        } else if (p.origin() != null) {
            out.println("이 프로젝트는 MergeGuard가 받아 온 저장소(" + p.origin() + ")라서 그 폴더에는 쓰지 않습니다.");
            out.println("직접 복제해 둔 폴더를 적어 주세요: mergeguard export " + p.id() + " <저장소 폴더>");
            return 1;
        } else {
            repo = p.repo();
        }
        if (repo == null || !Files.exists(repo.resolve(".git"))) {
            out.println("Git 저장소 최상위 폴더가 아닙니다: " + repo);
            return 1;
        }
        if (p.origin() != null && p.repo() != null && repo.toRealPath().equals(p.repo().toRealPath())) {
            out.println("MergeGuard가 받아 온 저장소 폴더에는 쓰지 않습니다. 직접 복제해 둔 폴더를 적어 주세요");
            return 1;
        }
        Bundle b = build(new CustomProjects(), p, Install.version(Install.app()));
        // 쓰기 전에 모두 본다. 하나라도 다르면 아무것도 쓰지 않는다.
        List<String> differs = new ArrayList<>();
        for (ExportFile f : b.files()) {
            Path target = repo.resolve(f.path());
            if (!f.path().equals(WORKFLOW) && !force && Files.exists(target) && !Files.readString(target).equals(f.content())) {
                differs.add(f.path());
            }
        }
        if (!differs.isEmpty()) {
            out.println("저장소에 이미 있는 파일과 내용이 다릅니다: " + String.join(", ", differs));
            out.println("아무것도 쓰지 않았습니다. 지금 등록된 내용으로 덮어쓰려면 --force 를 붙이세요");
            return 1;
        }
        List<String> written = new ArrayList<>();
        for (ExportFile f : b.files()) {
            Path target = repo.resolve(f.path());
            if (f.path().equals(WORKFLOW)) {
                if (!withWorkflow) {
                    continue;
                }
                if (Files.exists(target)) {
                    out.println("그대로 둠 " + f.path() + " (이미 있습니다)");
                    continue;
                }
            } else if (Files.exists(target) && Files.readString(target).equals(f.content())) {
                out.println("같음     " + f.path());
                continue;
            }
            Files.createDirectories(target.getParent());
            Files.writeString(target, f.content(), StandardCharsets.UTF_8);
            out.println("씀       " + f.path());
            written.add(f.path());
        }
        out.println("승인한 규칙 " + b.approved() + "개를 내보냈습니다 → " + repo
                + (b.pending() > 0 ? " (승인을 기다리는 초안 " + b.pending() + "개는 넣지 않았습니다)" : ""));
        if (!written.isEmpty()) {
            out.println("다음: 이 파일들을 커밋해 PR로 올리세요. CI는 저장소에 리뷰를 거쳐 합쳐진 규칙 파일을 승인된 규칙으로 봅니다.");
            out.println("  git -C " + repo + " add " + String.join(" ", written));
        }
        if (!withWorkflow && !Files.exists(repo.resolve(WORKFLOW))) {
            out.println("PR마다 점검하는 워크플로 예시도 필요하면 --workflow 를 붙여 다시 실행하세요 (" + WORKFLOW + ")");
        }
        return 0;
    }
}
