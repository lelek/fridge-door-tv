package net.gebarowski.fridgedoor;

import android.content.Intent;
import android.service.dreams.DreamService;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.webkit.WebView;

public class AmbientDream extends DreamService {
    private WebView web;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        // Interactive only so OK can be told apart from other keys; see dispatchKeyEvent.
        setInteractive(true);
        setFullscreen(true);
        setScreenBright(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = Dashboard.create(this, getWindow(), false, false);
        setContentView(web);
        PhoneServer.dashboardShown(this, this);
    }

    /** OK opens the app with its settings menu up, left and right change the photo; any other key just ends the screensaver. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                turnPhotoOrFinish(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            }
            if (ok) {
                startActivity(new Intent(this, PreviewActivity.class)
                        .putExtra(PreviewActivity.EXTRA_SETTINGS, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            }
            finish();
        }
        return true;
    }

    private void turnPhotoOrFinish(int direction) {
        web.evaluateJavascript("window.__turnPhoto ? window.__turnPhoto(" + direction + ") : false", turned -> {
            if (!"true".equals(turned)) finish();
        });
    }

    @Override
    public void onDetachedFromWindow() {
        PhoneServer.dashboardHidden(this, this);
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDetachedFromWindow();
    }
}
