package com.qtds35k.softbuzz;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Status, a style per app (for ring and vibrate mode alike), and a test that posts a notification built
 * like LINE's message channel (sound on, vibration off, LINE's pattern).
 *
 * From adb: am start --activity-single-top -n com.qtds35k.softbuzz/.MainActivity --ez simulate true
 * Add --ez buzzing true for a channel with vibration on (it buzzes in ring mode too).
 */
public class MainActivity extends Activity {
    private static final String TEST_CHANNEL = "simulated_line";
    private static final String TEST_BUZZ_CHANNEL = "simulated_buzz";
    /** LINE's message channel pattern, read off the phone with dumpsys notification. */
    private static final long[] LINE_PATTERN = {0, 330, 160, 100, 80, 140, 0};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> listed = new HashSet<>();
    private TextView status;
    private LinearLayout apps;
    private Button others;
    private boolean othersShown;
    private int testId = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        col.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("通知短震");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        col.addView(title);

        TextView about = new TextView(this);
        about.setText("把各 App 的通知震動換成你選的樣式，例如 LINE 的「吱~ 吱吱」換成輕輕一下。"
                + "響鈴模式和震動模式用同一個設定，沒設定的就是原樣。靜音模式、來電和鬧鐘都不受影響。"
                + "只看通知來自哪個 App，不讀內容；本 App 沒有網路權限。");
        about.setPadding(0, dp(8), 0, dp(16));
        col.addView(about);

        status = new TextView(this);
        status.setPadding(0, 0, 0, dp(16));
        col.addView(status);

        Button access = new Button(this);
        access.setText("通知存取權設定");
        access.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                listener().flattenToString())));
        col.addView(access);

        TextView appsLabel = new TextView(this);
        appsLabel.setText("各 App 的震動（點一下選樣式，選了會試震）\n"
                + "有發過通知的 App 會自動出現在這裡。\n"
                + "響鈴模式下，原本只響不震的 App 選了樣式，會在音效旁加震那一下。");
        appsLabel.setPadding(0, dp(24), 0, dp(8));
        col.addView(appsLabel);

        apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        col.addView(apps);

        others = new Button(this);
        others.setText("列出其他 App");
        others.setOnClickListener(v -> addOthers());
        col.addView(others);

        Button simulate = new Button(this);
        simulate.setText("模擬一則 LINE 訊息（3 秒後）");
        simulate.setOnClickListener(v -> simulateSoon(false));
        col.addView(simulate);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(col);
        setContentView(scroll);

        handleSimulate(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleSimulate(intent);
    }

    private void handleSimulate(Intent intent) {
        if (intent.getBooleanExtra("simulate", false)) {
            simulateSoon(intent.getBooleanExtra("buzzing", false));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean granted = nm.isNotificationListenerAccessGranted(listener());
        int ringer = TickService.ringerMode(this);
        String mode = ringer == AudioManager.RINGER_MODE_VIBRATE ? "震動"
                : ringer == AudioManager.RINGER_MODE_NORMAL ? "響鈴" : "靜音（不作用）";
        status.setText("通知存取權：" + (granted ? "已開啟" : "未開啟，請按下面的按鈕開啟")
                + "\n目前模式：" + mode);
        fillList();
    }

    private void fillList() {
        apps.removeAllViews();
        listed.clear();
        for (String pkg : Choices.listed(this)) addRow(pkg);
        if (othersShown) addOthers();
    }

    private void addRow(String pkg) {
        PackageManager pm = getPackageManager();
        ApplicationInfo info;
        try {
            info = pm.getApplicationInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return; // uninstalled since
        }
        if (!listed.add(pkg)) return;
        CharSequence label = pm.getApplicationLabel(info);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(pm.getApplicationIcon(info));
        row.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(dp(16), 0, 0, 0);
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        text.addView(name);
        TextView choice = new TextView(this);
        choice.setText(Ticker.STYLE_NAMES[Choices.style(this, pkg)]);
        choice.setAlpha(0.7f);
        text.addView(choice);
        row.addView(text);

        row.setOnClickListener(v -> choose(pkg, label, choice));
        apps.addView(row);
    }

    private void choose(String pkg, CharSequence label, TextView choice) {
        new AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(Ticker.STYLE_NAMES, Choices.style(this, pkg), (d, which) -> {
                    Choices.setStyle(this, pkg, which);
                    Ticker.tick(this, which);
                    choice.setText(Ticker.STYLE_NAMES[which]);
                })
                .setPositiveButton("完成", null)
                .show();
    }

    /** Every app on the home screen that is not listed yet, by name. */
    private void addOthers() {
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(launcher, 0);
        Collator collator = Collator.getInstance(Locale.TAIWAN);
        found.sort((a, b) -> collator.compare(a.loadLabel(pm).toString(), b.loadLabel(pm).toString()));
        List<String> pkgs = new ArrayList<>();
        for (ResolveInfo ri : found) {
            String pkg = ri.activityInfo.packageName;
            if (!pkg.equals(getPackageName()) && !pkgs.contains(pkg)) pkgs.add(pkg);
        }
        for (String pkg : pkgs) addRow(pkg);
        othersShown = true;
        others.setVisibility(View.GONE);
    }

    private ComponentName listener() {
        return new ComponentName(this, TickService.class);
    }

    /** The test notifications stand in for LINE. */
    static boolean isTest(String channelId) {
        return TEST_CHANNEL.equals(channelId) || TEST_BUZZ_CHANNEL.equals(channelId);
    }

    private void simulateSoon(boolean buzzing) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        handler.postDelayed(() -> postTestNotification(buzzing), 3000);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) simulateSoon(false);
    }

    /** Buzzing: the channel keeps vibration on, so it buzzes in ring mode as well. */
    private void postTestNotification(boolean buzzing) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        String id = buzzing ? TEST_BUZZ_CHANNEL : TEST_CHANNEL;
        NotificationChannel ch = new NotificationChannel(id,
                buzzing ? "模擬會震的訊息" : "模擬 LINE 訊息", NotificationManager.IMPORTANCE_HIGH);
        ch.setVibrationPattern(LINE_PATTERN);    // also switches vibration on, so:
        if (!buzzing) ch.enableVibration(false); // off again, the way LINE's channel is set
        nm.createNotificationChannel(ch);

        Notification n = new Notification.Builder(this, id)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("模擬 LINE 訊息")
                .setContentText("應該是 LINE 選的樣式")
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setTimeoutAfter(15000)
                .setAutoCancel(true)
                .build();
        nm.notify(testId++, n);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
