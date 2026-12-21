package mergeguard.server;

public enum RunStatus {
    QUEUED, RUNNING, DONE, FAILED;

    public String api() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
