package mergeguard.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;

/**
 * 등록 저장소를 읽고, 임시 병합과 수정안 커밋을 만든다. 작업 폴더를 체크아웃하지 않는다.
 * 병합·수정안의 Git 객체는 임시 폴더에 쓰므로 publish 전에는 원본 저장소에 아무것도 남지 않는다.
 */
final class GitReader implements AutoCloseable {
    record FileStat(String path, int added, int removed) {
    }

    record Merge(boolean clean, String tree, List<String> conflictFiles) {
    }

    record Change(String path, String content, String find, String replace) {
    }

    record Fix(String commit, String diff, List<String> files) {
    }

    /** AI 수정안은 소스와 테스트만 바꿀 수 있다. 빌드 파일은 이 PC에서 바로 실행되므로 막는다. */
    static final Pattern FIX_PATH = Pattern.compile("^(?!.*(^|/)\\.)(?!.*//)([A-Za-z0-9._-]+/)*src/(main|test)/[A-Za-z0-9._/-]{1,200}$");
    static final int MAX_FILE = 200_000;
    private static final String ZERO = "0".repeat(40);

    private final Path repo;
    private final Path tmp;
    private final Map<String, String> tempObjects;

    GitReader(Path repo) {
        this.repo = repo;
        try {
            this.tmp = Files.createTempDirectory("mergeguard-git-");
            Files.createDirectories(tmp.resolve("objects"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String objects = text(Map.of(), "rev-parse", "--path-format=absolute", "--git-path", "objects").strip();
        this.tempObjects = Map.of("GIT_OBJECT_DIRECTORY", tmp.resolve("objects").toString(),
                "GIT_ALTERNATE_OBJECT_DIRECTORIES", objects);
    }

    @Override
    public void close() {
        try (Stream<Path> s = Files.walk(tmp)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                p.toFile().setWritable(true);
                p.toFile().delete();
            });
        } catch (IOException ignored) {
            // 임시 폴더라 남아도 원본에는 영향이 없다.
        }
    }

    Optional<String> commit(String ref) {
        Out o = run(Map.of(), null, "rev-parse", "--verify", "--quiet", ref + "^{commit}");
        return o.code == 0 ? Optional.of(o.text().strip()) : Optional.empty();
    }

    /** 공통 조상이 정확히 하나일 때만 값이 있다. */
    Optional<String> base(String a, String b) {
        Out o = run(Map.of(), null, "merge-base", "--all", a, b);
        List<String> l = o.text().lines().filter(s -> !s.isBlank()).toList();
        return o.code == 0 && l.size() == 1 ? Optional.of(l.get(0).strip()) : Optional.empty();
    }

    List<FileStat> files(String from, String to) {
        List<FileStat> out = new ArrayList<>();
        for (String line : text(Map.of(), "-c", "core.quotePath=false", "diff", "--no-ext-diff", "--no-renames", "--numstat", from, to)
                .lines().toList()) {
            String[] p = line.split("\t", 3);
            out.add(new FileStat(p[2], p[0].equals("-") ? 0 : Integer.parseInt(p[0]), p[1].equals("-") ? 0 : Integer.parseInt(p[1])));
        }
        return out;
    }

    String diff(String from, String to) {
        return text(tempObjects, "-c", "core.quotePath=false", "diff", "--no-ext-diff", "--no-textconv", "--no-color", from, to);
    }

    /** @return 그 커밋에서 prefix 아래에 있는 파일 경로(없으면 빈 목록) */
    List<String> list(String treeish, String prefix) {
        Out o = run(Map.of(), null, "-c", "core.quotePath=false", "ls-tree", "-r", "--name-only", treeish, "--", prefix);
        return o.code == 0 ? o.text().lines().filter(l -> !l.isBlank()).toList() : List.of();
    }

    /** @return 그 커밋에서 prefix 아래 파일 가운데 정규식(확장)이 한 번이라도 맞는 파일 경로 */
    List<String> grep(String treeish, String regex, String prefix) {
        Out o = run(Map.of(), null, "-c", "core.quotePath=false", "grep", "-l", "-I", "-E", "-e", regex, treeish, "--", prefix);
        String head = treeish + ":";
        return o.code == 0 ? o.text().lines().filter(l -> l.startsWith(head)).map(l -> l.substring(head.length())).toList() : List.of();
    }

    /** @param treeish 커밋 또는 트리 ID */
    Optional<String> file(String treeish, String path) {
        Out o = run(tempObjects, null, "cat-file", "blob", treeish + ":" + path);
        return o.code == 0 ? Optional.of(o.text()) : Optional.empty();
    }

    Merge merge(String a, String b) {
        Out o = run(tempObjects, null, "-c", "core.quotePath=false", "merge-tree", "--write-tree", "--name-only", "--no-messages", a, b);
        List<String> l = o.text().lines().filter(s -> !s.isBlank()).toList();
        if (o.code > 1 || l.isEmpty()) {
            throw new IllegalStateException("git merge-tree 실패(Git 2.38 이상 필요): " + o.text());
        }
        return new Merge(o.code == 0, l.get(0), o.code == 0 ? List.of() : l.subList(1, l.size()));
    }

    /** 병합본 위에 수정 파일을 얹은 커밋을 임시 객체 폴더에 만든다. 같은 입력이면 항상 같은 커밋 ID다. */
    Fix fix(String a, String b, List<Change> changes, String message) {
        return build(tempObjects, a, b, changes, message);
    }

    /** 사람이 채택한 수정안을 원본 저장소의 새 브랜치로 만든다. 이미 있는 브랜치는 건드리지 않는다. */
    void publish(String a, String b, List<Change> changes, String message, String expectedCommit, String branch) {
        Optional<String> existing = commit("refs/heads/" + branch);
        if (existing.isPresent()) {
            if (existing.get().equals(expectedCommit)) {
                return;
            }
            throw new ApiException(HttpStatus.CONFLICT, "BRANCH_MOVED", "같은 이름의 다른 브랜치가 이미 있습니다: " + branch);
        }
        Fix f = build(Map.of(), a, b, changes, message);
        if (!f.commit().equals(expectedCommit)) {
            throw new IllegalStateException("수정안 커밋이 검토한 것과 다름: " + f.commit());
        }
        text(Map.of(), "update-ref", "refs/heads/" + branch, f.commit(), ZERO);
    }

    private Fix build(Map<String, String> objects, String a, String b, List<Change> changes, String message) {
        Merge m = merge(a, b);
        if (!m.clean()) {
            throw ApiException.badRequest("INVALID_FIX", "두 브랜치가 텍스트 충돌이라 병합본을 만들 수 없습니다: " + m.conflictFiles());
        }
        Map<String, String> env = new HashMap<>(objects);
        env.put("GIT_INDEX_FILE", tmp.resolve("index-" + System.nanoTime()).toString());
        if (objects.isEmpty()) {
            // 채택: 병합 트리를 원본 저장소의 객체로도 남긴다.
            text(env, "merge-tree", "--write-tree", "--no-messages", a, b);
        }
        text(env, "read-tree", m.tree());
        List<String> files = new ArrayList<>();
        for (Change c : changes) {
            if (c.path() == null || !FIX_PATH.matcher(c.path()).matches()) {
                throw ApiException.badRequest("INVALID_FIX", "src/main 또는 src/test 아래 파일만 고칠 수 있습니다: " + c.path());
            }
            String entry = text(env, "ls-files", "-s", "--", c.path());
            String mode = entry.isBlank() ? "100644" : entry.substring(0, 6);
            if (!mode.startsWith("100")) {
                throw ApiException.badRequest("INVALID_FIX", "일반 파일이 아닙니다: " + c.path());
            }
            String text = c.content();
            if (text == null) {
                String old = file(m.tree(), c.path()).orElseThrow(() -> ApiException.badRequest("INVALID_FIX",
                        "병합본에 없는 파일입니다. 새 파일은 content로 주세요: " + c.path()));
                int at = c.find() == null || c.find().isEmpty() ? -1 : old.indexOf(c.find());
                if (at < 0 || old.indexOf(c.find(), at + 1) >= 0 || c.replace() == null) {
                    throw ApiException.badRequest("INVALID_FIX", "find는 병합본 파일에서 정확히 한 번 나와야 합니다: " + c.path());
                }
                text = old.substring(0, at) + c.replace() + old.substring(at + c.find().length());
            }
            if (text.length() > MAX_FILE) {
                throw ApiException.badRequest("INVALID_FIX", "파일이 너무 큽니다: " + c.path());
            }
            Out blob = run(env, text.getBytes(StandardCharsets.UTF_8), "hash-object", "-w", "--no-filters", "--stdin");
            text(env, "update-index", "--add", "--cacheinfo", mode + "," + blob.text().strip() + "," + c.path());
            if (!files.contains(c.path())) {
                files.add(c.path());
            }
        }
        String tree = text(env, "write-tree").strip();
        if (tree.equals(m.tree())) {
            throw ApiException.badRequest("INVALID_FIX", "병합본과 달라진 내용이 없습니다");
        }
        String merged = text(env, "commit-tree", m.tree(), "-p", a, "-p", b, "-m", "MergeGuard merge for fix").strip();
        String commit = text(env, "commit-tree", tree, "-p", merged, "-m", message).strip();
        return new Fix(commit, text(env, "-c", "core.quotePath=false", "diff", "--no-ext-diff", "--no-textconv", "--no-color",
                m.tree(), tree), List.copyOf(files));
    }

    private record Out(int code, byte[] bytes) {
        String text() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private String text(Map<String, String> env, String... args) {
        Out o = run(env, null, args);
        if (o.code != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " 실패: " + o.text().strip());
        }
        return o.text();
    }

    private Out run(Map<String, String> env, byte[] stdin, String... args) {
        List<String> cmd = new ArrayList<>(List.of("git", "-C", repo.toString()));
        cmd.addAll(List.of(args));
        Path err = tmp.resolve("stderr-" + System.nanoTime());
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(err.toFile());
            pb.environment().putAll(Map.of("GIT_CONFIG_GLOBAL", "/dev/null", "GIT_CONFIG_NOSYSTEM", "1",
                    "GIT_TERMINAL_PROMPT", "0", "LC_ALL", "C",
                    "GIT_AUTHOR_NAME", "MergeGuard", "GIT_AUTHOR_EMAIL", "mergeguard@localhost.invalid",
                    "GIT_COMMITTER_NAME", "MergeGuard", "GIT_COMMITTER_EMAIL", "mergeguard@localhost.invalid"));
            pb.environment().putAll(Map.of("GIT_AUTHOR_DATE", "2000-01-01T00:00:00+0000",
                    "GIT_COMMITTER_DATE", "2000-01-01T00:00:00+0000"));
            pb.environment().putAll(env);
            Process p = pb.start();
            try (var out = p.getOutputStream()) {
                if (stdin != null) {
                    out.write(stdin);
                }
            }
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            p.getInputStream().transferTo(buf);
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return new Out(-1, "시간 초과".getBytes(StandardCharsets.UTF_8));
            }
            if (p.exitValue() != 0) {
                buf.write(Files.readAllBytes(err));
            }
            return new Out(p.exitValue(), buf.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
