package net.gebarowski.fridgedoor.googlephotos;

import net.gebarowski.fridgedoor.QrCode;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import net.gebarowski.fridgedoor.R;

/** Large-type views for the setup screen, readable from across a kitchen. */
final class SetupScreen {
    private static final int BACKGROUND = Color.rgb(17, 20, 24);
    private static final int BRIGHT = Color.WHITE;
    private static final int SOFT = Color.rgb(200, 204, 210);
    private static final int QR_TARGET_PX = 440;
    private static final int QR_QUIET_ZONE_MODULES = 4;

    final LinearLayout root;
    final Button chooseButton;
    final Button signOutButton;
    final Button retryButton;

    private final Context ctx;
    private final TextView message;
    private final TextView url;
    private final TextView codeLabel;
    private final TextView code;
    private final ImageView qr;
    private final TextView link;
    private final LinearLayout buttons;

    SetupScreen(Context ctx) {
        this.ctx = ctx;
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(BACKGROUND);
        int padding = dp(32);
        root.setPadding(padding * 2, padding, padding * 2, padding);

        root.addView(text(R.string.gp_title, 44, BRIGHT));
        message = text(0, 30, SOFT);
        url = text(0, 44, BRIGHT);
        codeLabel = text(R.string.gp_enter_code, 30, SOFT);
        code = text(0, 80, BRIGHT);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setLetterSpacing(0.1f);
        qr = new ImageView(ctx);
        qr.setScaleType(ImageView.ScaleType.CENTER);
        link = text(0, 20, SOFT);
        root.addView(message);
        root.addView(url);
        root.addView(codeLabel);
        root.addView(code);
        root.addView(qr);
        root.addView(link);

        buttons = new LinearLayout(ctx);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, dp(32), 0, 0);
        chooseButton = button(R.string.gp_choose_photos);
        signOutButton = button(R.string.gp_sign_out);
        retryButton = button(R.string.gp_try_again);
        root.addView(buttons);
    }

    void showMessage(CharSequence text) {
        message.setText(text);
        show(message);
        hide(url, codeLabel, code, qr, link, buttons);
    }

    void showCode(String verificationUrl, String userCode) {
        message.setText(R.string.gp_sign_in_steps);
        url.setText(withoutScheme(verificationUrl));
        code.setText(userCode);
        show(message, url, codeLabel, code);
        hide(qr, link, buttons);
    }

    void showPicker(String pickerUri) {
        message.setText(ctx.getString(R.string.gp_scan_to_pick, PhotoImport.MAX_PHOTOS));
        qr.setImageBitmap(qrBitmap(QrCode.encode(pickerUri)));
        link.setText(withoutScheme(pickerUri));
        show(message, qr, link);
        hide(url, codeLabel, code, buttons);
    }

    void showStatus(CharSequence text) {
        showMessage(text);
        showButtons(chooseButton, signOutButton);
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

    private static Bitmap qrBitmap(QrCode code) {
        int modules = code.size + 2 * QR_QUIET_ZONE_MODULES;
        int scale = Math.max(1, QR_TARGET_PX / modules);
        int side = modules * scale;
        int[] pixels = new int[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                int moduleX = x / scale - QR_QUIET_ZONE_MODULES;
                int moduleY = y / scale - QR_QUIET_ZONE_MODULES;
                boolean inCode = moduleX >= 0 && moduleX < code.size && moduleY >= 0 && moduleY < code.size;
                pixels[y * side + x] = inCode && code.isDark(moduleX, moduleY) ? Color.BLACK : Color.WHITE;
            }
        }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
    }

    private static String withoutScheme(String url) {
        return url.replaceFirst("^https?://", "");
    }

    private TextView text(int stringRes, int sp, int color) {
        TextView view = new TextView(ctx);
        if (stringRes != 0) view.setText(stringRes);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (color == BRIGHT) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(6), 0, dp(6));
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
