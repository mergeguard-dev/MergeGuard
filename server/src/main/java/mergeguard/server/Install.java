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

    /** cmd.exe가 .bat/.cmd의 인자를 다시 읽을 때 명령이나 변수로 바뀌는 글자. 따옴표와 줄바꿈도 인자의 경계를 깬다. */
    private static final java.util.regex.Pattern CMD_SPECIAL = java.util.regex.Pattern.compile("[&|<>^%!\"\r\n\u0000]");

    /**
     * .bat이나 .cmd를 띄우는 명령이면 인자에 cmd.exe가 다시 해석할 글자가 없는지 본다(BatBadBut, CVE-2024-3566 계열).
     * 있으면 띄우지 않고 IllegalArgumentException을 던진다. 다른 실행 파일이면 그대로 돌려준다.
     */
    static java.util.List<String> batSafe(java.util.List<String> cmd) {
        String exe = cmd.get(0).toLowerCase(java.util.Locale.ROOT);
        if (exe.endsWith(".bat") || exe.endsWith(".cmd")) {
            for (String arg : cmd.subList(1, cmd.size())) {
                if (CMD_SPECIAL.matcher(arg).find()) {
                    throw new IllegalArgumentException("윈도우 배치 파일에 넘기면 명령으로 읽힐 수 있는 글자(& | < > ^ % ! \" 줄바꿈)가 든 값이라 실행하지 않았습니다: " + arg);
                }
            }
        }
        return cmd;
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
