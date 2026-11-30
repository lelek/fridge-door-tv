package net.gebarowski.fridgedoor.googlephotos;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;

/** Work on its own thread whose callbacks reach the main thread only until it is cancelled. */
abstract class UiTask {
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private Thread thread;

    void start() {
        thread = new Thread(this::runSafely, getClass().getSimpleName());
        thread.start();
    }

    void cancel() {
        cancelled = true;
        if (thread != null) thread.interrupt();
    }

    abstract void work() throws IOException, InterruptedException;

    abstract void onFailed(SyncProblem problem);

    final void deliver(Runnable callback) {
        main.post(() -> {
            if (!cancelled) callback.run();
        });
    }

    private void runSafely() {
        try {
            work();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            Log.w("FridgeDoor", getClass().getSimpleName() + " failed: " + e.getMessage());
            SyncProblem problem = SyncProblem.of(e);
            deliver(() -> onFailed(problem));
        }
    }
}
