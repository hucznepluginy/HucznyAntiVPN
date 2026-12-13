package pl.hukalan.antivpn.universal.platform;

public interface Scheduler {

    void async(Runnable task);

    void repeatAsync(Runnable task, long seconds);

    /**
     * Runs the task on the platform's main thread: the global region on
     * Folia/Paper and the event loop on Velocity.
     */
    void sync(Runnable task);
}
