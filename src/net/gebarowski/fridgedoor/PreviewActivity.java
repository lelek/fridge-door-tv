package net.gebarowski.fridgedoor;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebView;

/** Launchable copy of the screensaver. OK on the remote opens the settings menu. */
public class PreviewActivity extends Activity {
    /** Open with the settings menu already up (OK pressed in the screensaver). */
    static final String EXTRA_SETTINGS = "settings";

    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = Dashboard.create(this, getWindow(), true, getIntent().getBooleanExtra(EXTRA_SETTINGS, false));
        setContentView(web);
    }

    @Override
    protected void onStart() {
        super.onStart();
        PhoneServer.dashboardShown(this, this);
    }

    @Override
    protected void onStop() {
        PhoneServer.dashboardHidden(this, this);
        super.onStop();
    }

    /** Back closes the menu if it is open, and only otherwise leaves the app. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.__back ? window.__back() : false", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
