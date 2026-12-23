package se.c8soft.curldesk.core;

public final class Cancellation {
    private volatile boolean cancelled;
    private Process process;
    public boolean isCancelled() { return cancelled; }
    public synchronized void attach(Process p) {
        process = p;
        if (cancelled) p.destroyForcibly();
    }
    public synchronized void detach() { process = null; }
    public synchronized void cancel() {
        cancelled = true;
        if (process != null) process.destroyForcibly();
    }
}
