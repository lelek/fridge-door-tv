package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import net.gebarowski.fridgedoor.R;

/** Large-type views for the setup screen, readable from across a kitchen. */
final class SetupScreen {
    private static final int BACKGROUND = Color.rgb(17, 20, 24);
    private static final int BRIGHT = Color.WHITE;
    private static final int SOFT = Color.rgb(200, 204, 210);

    final LinearLayout root;
    final Button syncButton;
    final Button signOutButton;
    final Button retryButton;

    private final Context ctx;
    private final TextView message;
    private final TextView url;
    private final TextView codeLabel;
    private final TextView code;
    private final LinearLayout buttons;

    SetupScreen(Context ctx) {
        this.ctx = ctx;
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(BACKGROUND);
        int padding = dp(64);
        root.setPadding(padding, padding, padding, padding);

        root.addView(text(R.string.gp_title, 44, BRIGHT, Typeface.DEFAULT_BOLD));
        message = text(0, 30, SOFT, Typeface.DEFAULT);
        url = text(0, 44, BRIGHT, Typeface.DEFAULT_BOLD);
        codeLabel = text(R.string.gp_enter_code, 30, SOFT, Typeface.DEFAULT);
        code = text(0, 80, BRIGHT, Typeface.MONOSPACE);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setLetterSpacing(0.1f);
        root.addView(message);
        root.addView(url);
        root.addView(codeLabel);
        root.addView(code);

        buttons = new LinearLayout(ctx);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, dp(32), 0, 0);
        syncButton = button(R.string.gp_sync_now);
        signOutButton = button(R.string.gp_sign_out);
        retryButton = button(R.string.gp_try_again);
        root.addView(buttons);
    }

    void showMessage(CharSequence text) {
        message.setText(text);
        show(message);
        hide(url, codeLabel, code, buttons);
    }

    void showCode(String verificationUrl, String userCode) {
        message.setText(R.string.gp_sign_in_steps);
        url.setText(withoutScheme(verificationUrl));
        code.setText(userCode);
        show(message, url, codeLabel, code);
        hide(buttons);
    }

    void showStatus(CharSequence text) {
        showMessage(text);
        showButtons(syncButton, signOutButton);
    }

    void showProblem(CharSequence text) {
        showMessage(text);
        showButtons(retryButton);
    }

    private void showButtons(Button... visible) {
        buttons.removeAllViews();
        for (Button b : visible) buttons.addView(b);
        show(buttons);
        visible[0].requestFocus();
    }

    private static String withoutScheme(String url) {
        return url.replaceFirst("^https?://", "");
    }

    private TextView text(int stringRes, int sp, int color, Typeface typeface) {
        TextView view = new TextView(ctx);
        if (stringRes != 0) view.setText(stringRes);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(typeface);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(8), 0, dp(8));
        return view;
    }

    private Button button(int stringRes) {
        Button button = new Button(ctx);
        button.setText(stringRes);
        button.setTextSize(28);
        button.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(16), 0, dp(16), 0);
        button.setLayoutParams(params);
        return button;
    }

    private static void show(View... views) {
        for (View v : views) v.setVisibility(View.VISIBLE);
    }

    private static void hide(View... views) {
        for (View v : views) v.setVisibility(View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
