package mergeguard.server;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 저장소 안에서 따로 빌드할 수 있는 프로젝트 폴더. 연결 파일의 projectDir에 적을 후보다. 경로만 보고 정하며 빌드하거나 실행하지 않는다.
 *
 * gradlew가 있는 폴더는 그 자체로 한 프로젝트다. pom.xml은 하위 모듈에도 있으므로, 위쪽 폴더에 pom.xml이 없는 것만 프로젝트로 본다.
 *
 * @param root 저장소 맨 위에서 빌드할 수 있는지
 * @param sub  하위 폴더의 프로젝트(이름순)
 */
record ProjectFolders(boolean root, List<String> sub) {
    private static final int MAX = 50;
    /** 빌드 결과물과 받아 온 의존성. 소스 폴더(src) 안에서는 같은 이름의 패키지일 수 있어 건너뛰지 않는다 */
    private static final Set<String> SKIP = Set.of("build", "target", "out", "dist", "node_modules");
    private static final int MAX_DEPTH = 30;

    /** @param files 저장소 맨 위에서 본 파일 경로(/로 나눔) */
    static ProjectFolders of(Collection<String> files) {
        Set<String> gradle = new TreeSet<>();
        Set<String> maven = new TreeSet<>();
        for (String f : files) {
            int slash = f.lastIndexOf('/');
            String name = f.substring(slash + 1);
            String dir = slash < 0 ? "" : f.substring(0, slash);
            if (("/" + dir + "/").contains("/src/")) {
                continue; // 시험 자료나 틀로 넣어 둔 프로젝트
            }
            if (name.equals("gradlew")) {
                gradle.add(dir);
            } else if (name.equals("pom.xml")) {
                maven.add(dir);
            }
        }
        Set<String> all = new TreeSet<>(gradle);
        for (String d : maven) {
            if (maven.stream().noneMatch(up -> !up.equals(d) && inside(d, up))) {
                all.add(d);
            }
        }
        boolean root = all.remove("");
        return new ProjectFolders(root, all.stream().limit(MAX).toList());
    }

    /** 작업 폴더에서 읽는다. 읽지 못하면 하위 폴더가 없는 것으로 본다. */
    static ProjectFolders of(Path repo) {
        try {
            return of(files(repo));
        } catch (IOException e) {
            return new ProjectFolders(Files.isRegularFile(repo.resolve("gradlew")) || Files.isRegularFile(repo.resolve("pom.xml")), List.of());
        }
    }

    /** 이 파일이 속한 하위 프로젝트 폴더. 어느 하위 프로젝트에도 들지 않으면 null(저장소 맨 위의 것) */
    String owner(String file) {
        String best = null;
        for (String d : sub) {
            if (inside(file, d) && (best == null || d.length() > best.length())) {
                best = d;
            }
        }
        return best;
    }

    private static boolean inside(String path, String dir) {
        return dir.isEmpty() || path.startsWith(dir + "/");
    }

    /** 작업 폴더의 파일 경로. 숨은 폴더와 빌드 결과물은 건너뛰고 링크는 따라가지 않는다. */
    static List<String> files(Path repo) throws IOException {
        List<String> out = new ArrayList<>();
        Files.walkFileTree(repo, Set.of(), MAX_DEPTH, new SimpleFileVisitor<>() {
            private boolean source(Path p) {
                return ("/" + repo.relativize(p).toString().replace('\\', '/')).contains("/src/");
            }

            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                String name = d.equals(repo) || d.getFileName() == null ? "" : d.getFileName().toString();
                return name.startsWith(".") || (SKIP.contains(name) && !source(d)) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                if (a.isRegularFile()) {
                    out.add(repo.relativize(f).toString().replace('\\', '/'));
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path f, IOException e) {
                return FileVisitResult.CONTINUE; // 읽을 수 없는 폴더 하나 때문에 전체를 멈추지 않는다
            }
        });
        out.sort(null);
        return out;
    }

    /** 어느 깊이에 있든 src/main 아래의 자바, 코틀린 소스인지 */
    static boolean mainSource(String path) {
        return ("/" + path).contains("/src/main/") && (path.endsWith(".java") || path.endsWith(".kt"));
    }
}
