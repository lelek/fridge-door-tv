package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One background thread for every import and sign-out, so they never overlap. While the
 * dashboard runs it also finishes, now and then, a pick the user completed on the phone
 * after leaving the setup screen.
 */
final class SyncWorker {
    private static final long CHECK_PERIOD_MINUTES = 15;
    private static final ScheduledExecutorService THREAD = Executors.newSingleThreadScheduledExecutor();
    private static final AtomicBoolean periodicStarted = new AtomicBoolean();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SyncWorker() {}

    static void startPeriodicImport(Context ctx) {
        if (!periodicStarted.compareAndSet(false, true)) return;
        Context app = ctx.getApplicationContext();
        THREAD.scheduleWithFixedDelay(() -> importPicked(app), 0, CHECK_PERIOD_MINUTES, TimeUnit.MINUTES);
    }

    static void importNow(Context ctx, Runnable onDoneOnMainThread) {
        Context app = ctx.getApplicationContext();
        THREAD.execute(() -> {
            importPicked(app);
            MAIN.post(onDoneOnMainThread);
        });
    }

    static void signOut(Context ctx, Runnable onDoneOnMainThread) {
        Context app = ctx.getApplicationContext();
        THREAD.execute(() -> {
            SignOut.run(app);
            MAIN.post(onDoneOnMainThread);
        });
    }

    private static void importPicked(Context app) {
        try {
            new PhotoImport(app).run();
        } catch (RuntimeException e) {
            Log.e("FridgeDoor", "Google Photos import crashed", e);
        }
    }
}
