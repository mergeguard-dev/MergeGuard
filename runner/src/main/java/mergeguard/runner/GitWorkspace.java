package mergeguard.runner;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 원본 저장소는 읽기만 하고, 버전마다 새 임시 복제본에서 체크아웃·병합한다.
 * 임시 병합 커밋의 작성자와 날짜를 고정해 같은 A·B면 같은 MERGED 커밋 ID가 나온다.
 */
final class GitWorkspace {
    record MergeResult(boolean merged, String mergedCommit, List<String> conflictFiles, String output) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** 사용자 전역 설정(훅, 병합 드라이버, 서명)의 영향을 막고 병합 커밋을 재현 가능하게 한다. */
    private static final Map<String, String> ENV = Map.of(
            "GIT_CONFIG_GLOBAL", "/dev/null",
            "GIT_CONFIG_NOSYSTEM", "1",
            "GIT_TERMINAL_PROMPT", "0",
            "GIT_AUTHOR_NAME", "MergeGuard",
            "GIT_AUTHOR_EMAIL", "mergeguard@localhost.invalid",
            "GIT_COMMITTER_NAME", "MergeGuard",
            "GIT_COMMITTER_EMAIL", "mergeguard@localhost.invalid",
            "GIT_AUTHOR_DATE", "2000-01-01T00:00:00+0000",
            "GIT_COMMITTER_DATE", "2000-01-01T00:00:00+0000",
            "LC_ALL", "C");

    private GitWorkspace() {
    }

    static Exec.Result git(Path dir, String... args) {
        List<String> cmd = new ArrayList<>(List.of("git", "-C", dir.toString()));
        cmd.addAll(List.of(args));
        return Exec.run(cmd, null, ENV, TIMEOUT, null);
    }

    static boolean isRepository(Path repo) {
        return git(repo, "rev-parse", "--git-dir").ok();
    }

    /** 원본이 바뀌지 않았는지 비교하기 위한 상태 요약: HEAD, 모든 ref, 작업 폴더 변경. */
    static String snapshot(Path repo) {
        return git(repo, "rev-parse", "HEAD").output()
                + git(repo, "symbolic-ref", "-q", "HEAD").output()
                + git(repo, "for-each-ref", "--format=%(objectname) %(refname)").output()
                + git(repo, "status", "--porcelain=v1", "--untracked-files=all").output()
                + git(repo, "worktree", "list", "--porcelain").output();
    }

    static Optional<String> resolveCommit(Path repo, String ref) {
        Exec.Result r = git(repo, "rev-parse", "--verify", "--quiet", ref + "^{commit}");
        return r.ok() ? Optional.of(r.output().strip()) : Optional.empty();
    }

    /**
     * 두 커밋의 내용이 mergeguard 폴더의 JSON(규칙, 연결 파일, 입력)을 빼면 같은지. 확인한 기록을 규칙 파일에 넣은 커밋을
     * 코드 변경으로 세지 않으려고 쓴다. 커밋을 찾지 못하거나(얕은 복제, 강제 푸시) 비교하지 못하면 같다고 하지 않는다.
     */
    static boolean sameCode(Path repo, String then, String now) {
        Exec.Result r = git(repo, "-c", "core.quotePath=false", "diff-tree", "-r", "--no-renames", "--name-only", then, now);
        return r.ok() && r.output().lines().allMatch(f -> f.startsWith("mergeguard/") && f.endsWith(".json"));
    }

    /** 공통 조상 후보 전부. 정확히 하나일 때만 BASE로 쓴다. */
    static List<String> mergeBases(Path repo, String commitA, String commitB) {
        Exec.Result r = git(repo, "merge-base", "--all", commitA, commitB);
        if (!r.ok()) {
            return List.of();
        }
        return r.output().lines().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** 원본을 새 폴더로 복제해 지정 커밋을 분리 체크아웃한다. 원본에는 쓰지 않는다. */
    static Exec.Result cloneAt(Path repo, String commit, Path dest) {
        Exec.Result c = Exec.run(List.of("git", "clone", "--quiet", "--no-hardlinks", "--no-checkout",
                repo.toAbsolutePath().toString(), dest.toString()), null, ENV, TIMEOUT, null);
        if (!c.ok()) {
            return c;
        }
        return git(dest, "checkout", "--quiet", "--detach", commit);
    }

    /** commitA가 체크아웃된 임시 복제본에 commitB를 합친다. 충돌 해결은 시도하지 않는다. */
    static MergeResult mergeInto(Path tempClone, String commitB) {
        Exec.Result m = git(tempClone, "merge", "--no-ff", "--no-edit", "-m", "MergeGuard temporary merge", commitB);
        if (m.ok()) {
            return new MergeResult(true, git(tempClone, "rev-parse", "HEAD").output().strip(), List.of(), m.output());
        }
        List<String> conflicts = git(tempClone, "diff", "--name-only", "--diff-filter=U").output().lines()
                .map(String::strip).filter(s -> !s.isEmpty()).toList();
        return new MergeResult(false, null, conflicts, m.output());
    }
}
