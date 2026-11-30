package net.gebarowski.fridgedoor.googlephotos;

import android.app.Activity;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.WindowManager;
import net.gebarowski.fridgedoor.R;

/** Native setup screen: sign-in code, then sync status with sign-out. Works with the D-pad. */
public class SetupActivity extends Activity implements SignIn.Listener {
    private SetupScreen screen;
    private AccountStore store;
    private SignIn signIn;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store = new AccountStore(this);
        screen = new SetupScreen(this);
        screen.syncButton.setOnClickListener(v -> syncNow());
        screen.signOutButton.setOnClickListener(v -> signOut());
        screen.retryButton.setOnClickListener(v -> showCurrentState());
        setContentView(screen.root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        showCurrentState();
    }

    @Override
    protected void onStop() {
        stopSignIn();
        super.onStop();
    }

    @Override
    public void onCode(DeviceCode code) {
        screen.showCode(code.verificationUrl, code.userCode);
    }

    @Override
    public void onWaitingForAlbums() {
        screen.showMessage(getString(R.string.gp_waiting_for_albums));
    }

    @Override
    public void onSignedIn() {
        syncNow();
    }

    @Override
    public void onFailed(SyncProblem problem) {
        screen.showProblem(getString(problem.message));
    }

    private void showCurrentState() {
        ClientConfig client = ClientConfig.load(this);
        if (client == null) screen.showProblem(getString(SyncProblem.NO_CLIENT.message));
        else if (store.isSignedIn()) showStatus();
        else startSignIn(client);
    }

    private void startSignIn(ClientConfig client) {
        stopSignIn();
        screen.showMessage(getString(R.string.gp_starting));
        signIn = new SignIn(this, client, this);
        signIn.start();
    }

    private void stopSignIn() {
        if (signIn != null) signIn.cancel();
        signIn = null;
    }

    private void syncNow() {
        screen.showMessage(getString(R.string.gp_syncing));
        SyncWorker.syncNow(this, () -> whileOpen(this::showStatus));
    }

    private void signOut() {
        screen.showMessage(getString(R.string.gp_sign_out) + "…");
        SyncWorker.signOut(this, () -> whileOpen(this::showCurrentState));
    }

    private void showStatus() {
        StringBuilder text = new StringBuilder(getString(R.string.gp_signed_in))
                .append("\n").append(getString(R.string.gp_photo_count, store.photoCount()))
                .append("\n").append(getString(R.string.gp_last_sync, lastSyncText()));
        SyncProblem problem = store.problem();
        if (problem != SyncProblem.NONE) text.append("\n\n").append(getString(problem.message));
        text.append("\n\n").append(getString(R.string.gp_albums_hint, getString(R.string.app_name)));
        screen.showStatus(text);
    }

    private String lastSyncText() {
        long at = store.lastSyncAt();
        if (at == 0) return getString(R.string.gp_never);
        return DateUtils.formatDateTime(this, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME);
    }

    private void whileOpen(Runnable action) {
        if (!isDestroyed()) action.run();
    }
}
