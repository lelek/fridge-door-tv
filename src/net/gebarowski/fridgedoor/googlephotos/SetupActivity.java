package net.gebarowski.fridgedoor.googlephotos;

import android.app.Activity;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.WindowManager;
import net.gebarowski.fridgedoor.R;
import java.util.UUID;

/** Native setup screen: sign-in code, picker QR code, then status with sign-out. Works with the D-pad. */
public class SetupActivity extends Activity implements SignIn.Listener, Picking.Listener {
    private SetupScreen screen;
    private AccountStore store;
    private UiTask task;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store = new AccountStore(this);
        screen = new SetupScreen(this);
        screen.chooseButton.setOnClickListener(v -> startPicking(UUID.randomUUID().toString()));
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
        stopTask();
        super.onStop();
    }

    @Override
    public void onCode(DeviceCode code) {
        screen.showCode(code.verificationUrl, code.userCode);
    }

    @Override
    public void onSignedIn(String requestId) {
        startPicking(requestId);
    }

    @Override
    public void onPickerReady(String pickerUri) {
        screen.showPicker(pickerUri);
    }

    @Override
    public void onPicked() {
        importPicked();
    }

    @Override
    public void onFailed(SyncProblem problem) {
        screen.showProblem(getString(problem.message));
    }

    private void showCurrentState() {
        ClientConfig client = ClientConfig.load(this);
        if (client == null) screen.showProblem(getString(SyncProblem.NO_CLIENT.message));
        else if (!store.isSignedIn()) startTask(new SignIn(this, client, this), R.string.gp_starting);
        else if (!store.pendingSessionId().isEmpty()) importPicked();
        else showStatus();
    }

    private void startPicking(String requestId) {
        ClientConfig client = ClientConfig.load(this);
        if (client == null) showCurrentState();
        else startTask(new Picking(this, client, requestId, this), R.string.gp_opening_picker);
    }

    private void startTask(UiTask next, int waitingMessage) {
        stopTask();
        screen.showMessage(getString(waitingMessage));
        task = next;
        task.start();
    }

    private void stopTask() {
        if (task != null) task.cancel();
        task = null;
    }

    private void importPicked() {
        screen.showMessage(getString(R.string.gp_downloading));
        SyncWorker.importNow(this, () -> whileOpen(this::showStatus));
    }

    private void signOut() {
        screen.showMessage(getString(R.string.gp_signing_out));
        SyncWorker.signOut(this, () -> whileOpen(this::showCurrentState));
    }

    private void showStatus() {
        StringBuilder text = new StringBuilder(getString(R.string.gp_signed_in))
                .append("\n").append(getString(R.string.gp_photo_count, store.photoCount()))
                .append("\n").append(getString(R.string.gp_last_import, lastImportText()));
        SyncProblem problem = store.problem();
        if (problem != SyncProblem.NONE) text.append("\n\n").append(getString(problem.message));
        text.append("\n\n").append(getString(R.string.gp_choose_hint));
        screen.showStatus(text);
    }

    private String lastImportText() {
        long at = store.lastImportAt();
        if (at == 0) return getString(R.string.gp_never);
        return DateUtils.formatDateTime(this, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME);
    }

    private void whileOpen(Runnable action) {
        if (!isDestroyed()) action.run();
    }
}
