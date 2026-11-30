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
 * One background thread for every sync and sign-out, so they never overlap. Syncs run while
 * the dashboard is alive: at start and every few hours, which keeps the device far below
 * the Ambient API limit of 240 list requests a day.
 */
final class SyncWorker {
    private static final long SYNC_PERIOD_HOURS = 3;
    private static final ScheduledExecutorService THREAD = Executors.newSingleThreadScheduledExecutor();
    private static final AtomicBoolean periodicStarted = new AtomicBoolean();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SyncWorker() {}

    static void startPeriodicSync(Context ctx) {
        if (!periodicStarted.compareAndSet(false, true)) return;
        Context app = ctx.getApplicationContext();
        THREAD.scheduleWithFixedDelay(() -> sync(app), 0, SYNC_PERIOD_HOURS, TimeUnit.HOURS);
    }

    static void syncNow(Context ctx, Runnable onDoneOnMainThread) {
        Context app = ctx.getApplicationContext();
        THREAD.execute(() -> {
            sync(app);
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

    private static void sync(Context app) {
        try {
            new PhotoSync(app).run();
        } catch (RuntimeException e) {
            Log.e("FridgeDoor", "Google Photos sync crashed", e);
        }
    }
}
