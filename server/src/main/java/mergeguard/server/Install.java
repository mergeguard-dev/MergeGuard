package mergeguard.server;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 설치본으로 켰는지, 소스 폴더에서 켰는지에 따라 달라지는 위치.
 * 설치본의 실행 스크립트(packaging/mergeguard)가 MERGEGUARD_APP에 설치 폴더를 넣어 준다. 없으면 소스 폴더(server/) 기준이다.
 */
final class Install {
    private Install() {
    }

    static Path app() {
        return app(System.getenv("MERGEGUARD_APP"));
    }

    static Path app(String env) {
        return env == null || env.isBlank() ? null : Path.of(env).toAbsolutePath().normalize();
    }

    /** @param serverDir 소스 폴더에서 켰을 때의 server/ 폴더 */
    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");

    static Path runner(Path app, Path serverDir) {
        return script(app != null ? app.resolve("runner/bin/mergeguard-run")
                : serverDir.resolve("../runner/build/install/mergeguard-run/bin/mergeguard-run").normalize(), ".bat", WINDOWS);
    }

    static Path cli(Path app) {
        return script(app != null ? app.resolve("bin/mergeguard") : Path.of("bin/mergeguard").toAbsolutePath().normalize(), ".cmd", WINDOWS);
    }

    /** 윈도우에서는 같은 이름의 윈도우용 스크립트(.bat, .cmd)를 쓴다. 이미 확장자가 붙어 있으면 그대로 둔다. */
    static Path script(Path unix, String ext, boolean windows) {
        String name = unix.getFileName().toString();
        return !windows || name.contains(".") ? unix : unix.resolveSibling(name + ext);
    }

    static Path plugin(Path app) {
        return app != null ? app.resolve("plugin") : Path.of("../plugin").toAbsolutePath().normalize();
    }

    /** @return 설치본의 판 번호. 소스 폴더에서 켰으면 dev */
    static String version(Path app) {
        try {
            return app == null ? "dev" : Files.readString(app.resolve("VERSION")).strip();
        } catch (java.io.IOException e) {
            return "unknown";
        }
    }
}
