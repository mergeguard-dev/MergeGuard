package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 빌드 없이 Git 동작만 확인한다. 테스트마다 작은 임시 저장소를 만든다. */
class GitWorkspaceTest {
    @TempDir
    Path tmp;
    Path repo;

    @BeforeEach
    void 저장소_준비() throws IOException {
        repo = Files.createDirectories(tmp.resolve("origin"));
        git("init", "-q", "-b", "main");
        write("shared.txt", "line1\nline2\nline3\n");
        commit("base");
        git("switch", "-q", "-c", "a", "main");
        write("a.txt", "from a\n");
        commit("a adds a.txt");
        git("switch", "-q", "-c", "b", "main");
        write("b.txt", "from b\n");
        commit("b adds b.txt");
        git("switch", "-q", "-c", "a-edit", "main");
        write("shared.txt", "line1\nA changed\nline3\n");
        commit("a edits line2");
        git("switch", "-q", "-c", "b-edit", "main");
        write("shared.txt", "line1\nB changed\nline3\n");
        commit("b edits line2");
        git("switch", "-q", "main");
    }

    @Test
    void 서로_다른_파일을_바꾼_두_브랜치는_임시_복제본에서_자동_병합되고_원본은_그대로다() {
        String before = GitWorkspace.snapshot(repo);
        String a = GitWorkspace.resolveCommit(repo, "a").orElseThrow();
        String b = GitWorkspace.resolveCommit(repo, "b").orElseThrow();
        assertEquals(List.of(GitWorkspace.resolveCommit(repo, "main").orElseThrow()),
                GitWorkspace.mergeBases(repo, a, b), "공통 조상은 main 하나여야 한다");

        Path clone = tmp.resolve("merged");
        assertTrue(GitWorkspace.cloneAt(repo, a, clone).ok());
        GitWorkspace.MergeResult m = GitWorkspace.mergeInto(clone, b);

        assertTrue(m.merged(), "파일이 겹치지 않으면 병합에 성공해야 한다: " + m.output());
        assertTrue(Files.exists(clone.resolve("a.txt")) && Files.exists(clone.resolve("b.txt")),
                "병합본에는 두 브랜치의 파일이 모두 있어야 한다");
        assertEquals(before, GitWorkspace.snapshot(repo), "원본 저장소의 HEAD·ref·작업 폴더가 바뀌면 안 된다");
    }

    @Test
    void mergeguard_폴더의_JSON만_바뀌었으면_같은_코드이고_모르면_같다고_하지_않는다() throws IOException {
        String then = GitWorkspace.resolveCommit(repo, "main").orElseThrow();
        Files.createDirectories(repo.resolve("mergeguard/inputs"));
        write("mergeguard/rules.json", "[]\n");
        write("mergeguard/inputs/재고.json", "{}\n");
        commit("rules");
        String rules = GitWorkspace.resolveCommit(repo, "main").orElseThrow();
        assertTrue(GitWorkspace.sameCode(repo, then, rules));

        // 코드가 함께 바뀌었거나, 같은 폴더라도 JSON이 아니거나, 이름만 비슷한 폴더면 코드 변경이다
        assertFalse(GitWorkspace.sameCode(repo, then, GitWorkspace.resolveCommit(repo, "a").orElseThrow()));
        write("mergeguard/Main.java", "class Main {}\n");
        commit("code in the folder");
        assertFalse(GitWorkspace.sameCode(repo, rules, GitWorkspace.resolveCommit(repo, "main").orElseThrow()));
        git("switch", "-q", "-c", "nested", rules);
        Files.createDirectories(repo.resolve("src/mergeguard"));
        write("src/mergeguard/rules.json", "[]\n");
        commit("nested");
        assertFalse(GitWorkspace.sameCode(repo, rules, GitWorkspace.resolveCommit(repo, "nested").orElseThrow()));
        // 코드를 규칙 폴더로 옮긴 것도 코드 변경이다
        git("switch", "-q", "-c", "moved", rules);
        git("mv", "shared.txt", "mergeguard/shared.json");
        commit("moved");
        assertFalse(GitWorkspace.sameCode(repo, rules, GitWorkspace.resolveCommit(repo, "moved").orElseThrow()));

        // 찾을 수 없는 커밋
        assertFalse(GitWorkspace.sameCode(repo, "1".repeat(40), rules));
        // 얕은 복제에는 확인할 때의 커밋이 없다
        git("switch", "-q", "main");
        Path shallow = tmp.resolve("shallow");
        git("clone", "-q", "--depth", "1", repo.toUri().toString(), shallow.toString());
        assertFalse(GitWorkspace.sameCode(shallow, then, GitWorkspace.resolveCommit(shallow, "HEAD").orElseThrow()));
    }

    @Test
    void 같은_A와_B를_다시_병합하면_같은_MERGED_커밋_ID가_나온다() {
        String a = GitWorkspace.resolveCommit(repo, "a").orElseThrow();
        String b = GitWorkspace.resolveCommit(repo, "b").orElseThrow();
        Path first = tmp.resolve("m1");
        Path second = tmp.resolve("m2");
        GitWorkspace.cloneAt(repo, a, first);
        GitWorkspace.cloneAt(repo, a, second);

        assertEquals(GitWorkspace.mergeInto(first, b).mergedCommit(), GitWorkspace.mergeInto(second, b).mergedCommit(),
                "임시 병합 커밋의 작성자·날짜를 고정했으므로 ID가 같아야 한다");
    }

    @Test
    void 같은_줄을_다르게_고치면_충돌_파일을_보고하고_병합_커밋을_만들지_않는다() {
        String before = GitWorkspace.snapshot(repo);
        String a = GitWorkspace.resolveCommit(repo, "a-edit").orElseThrow();
        String b = GitWorkspace.resolveCommit(repo, "b-edit").orElseThrow();
        Path clone = tmp.resolve("conflict");
        GitWorkspace.cloneAt(repo, a, clone);

        GitWorkspace.MergeResult m = GitWorkspace.mergeInto(clone, b);

        assertFalse(m.merged(), "충돌을 추측으로 해결하면 안 된다");
        assertEquals(List.of("shared.txt"), m.conflictFiles());
        assertEquals(null, m.mergedCommit());
        assertEquals(before, GitWorkspace.snapshot(repo));
    }

    @Test
    void 공통_조상이_없으면_빈_목록을_돌려준다() throws IOException {
        git("switch", "-q", "--orphan", "unrelated");
        write("other.txt", "x\n");
        commit("unrelated root");
        git("switch", "-q", "main");

        assertEquals(List.of(), GitWorkspace.mergeBases(repo,
                GitWorkspace.resolveCommit(repo, "a").orElseThrow(),
                GitWorkspace.resolveCommit(repo, "unrelated").orElseThrow()));
    }

    @Test
    void 없는_브랜치_이름은_해석하지_않는다() {
        assertTrue(GitWorkspace.resolveCommit(repo, "no-such-branch").isEmpty());
    }

    private void write(String name, String content) throws IOException {
        Files.writeString(repo.resolve(name), content);
    }

    private void commit(String message) {
        git("add", "-A");
        git("commit", "-q", "-m", message);
    }

    private void git(String... args) {
        Exec.Result r = GitWorkspace.git(repo, args);
        assertTrue(r.ok(), "git " + String.join(" ", args) + " 실패: " + r.output());
    }
}
