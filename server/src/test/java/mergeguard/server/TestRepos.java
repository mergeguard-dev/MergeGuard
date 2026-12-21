package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 테스트용 로컬 Git 저장소. 실제 notice-lab과 같은 브랜치 이름만 가진다. */
final class TestRepos {
    private TestRepos() {
    }

    static Path noticeLike(Path dir) throws IOException, InterruptedException {
        Files.createDirectories(dir);
        git(dir, "init", "-q", "-b", "main");
        Files.writeString(dir.resolve("README.md"), "base\n");
        git(dir, "add", ".");
        git(dir, "commit", "-q", "-m", "base");
        for (String b : List.of("feature/department", "feature/keyword", "fix/dedupe-recipients")) {
            git(dir, "branch", b);
        }
        return dir;
    }

    /** 두 기능이 실제로 다른 파일을 고치는 저장소. 등록(gradlew)과 분석·수정안 테스트용. */
    static Path orders(Path dir) throws IOException, InterruptedException {
        Files.createDirectories(dir.resolve("src/main/java"));
        git(dir, "init", "-q", "-b", "main");
        Files.writeString(dir.resolve("gradlew"), "#!/bin/sh\n");
        Files.writeString(dir.resolve("build.gradle"), "plugins {}\n");
        Files.writeString(dir.resolve("src/main/java/Order.java"), "class Order {\n    int price;\n    int payable;\n}\n");
        git(dir, "add", ".");
        git(dir, "commit", "-q", "-m", "base");
        for (String[] f : new String[][] {{"feature/coupon", "Coupon"}, {"feature/point", "Point"}}) {
            git(dir, "switch", "-q", "-c", f[0], "main");
            Files.writeString(dir.resolve("src/main/java/" + f[1] + ".java"),
                    "class " + f[1] + " {\n    void use(Order o, int n) {\n        if (n > o.price) return;\n        o.payable -= n;\n    }\n}\n");
            git(dir, "add", ".");
            git(dir, "commit", "-q", "-m", f[1]);
        }
        git(dir, "switch", "-q", "-c", "feature/conflict", "main");
        Files.writeString(dir.resolve("src/main/java/Coupon.java"), "class Coupon { int other; }\n");
        git(dir, "add", ".");
        git(dir, "commit", "-q", "-m", "conflict");
        git(dir, "switch", "-q", "main");
        return dir;
    }

    static void git(Path dir, String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("git", "-c", "user.name=t", "-c", "user.email=t@example.invalid",
                "-c", "commit.gpgsign=false"));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + ": " + out);
        }
    }
}
