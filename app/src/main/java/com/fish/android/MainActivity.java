package com.fish.android;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;

/**
 * fish for Android —— 全屏网页容器
 * 无浏览器 UI，右边缘滑动呼出设置面板
 */
public class MainActivity extends Activity {

    private static final String PREF = "fish_pref";
    private static final String KEY_URL = "url";
    private static final String KEY_SITES = "sites";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_UA = "desktop_ua";
    private static final String DEFAULT_URL = "https://www.baidu.com";

    // iOS 风配色
    private static final int BLUE = Color.parseColor("#007AFF");
    private static final int TEXT = Color.parseColor("#1C1C1E");
    private static final int SUB = Color.parseColor("#8E8E93");
    private static final int CARD = Color.parseColor("#F2F2F7");

    private WebView web;
    private SharedPreferences prefs;

    // 视频全屏相关
    private FrameLayout root;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    // 设置面板
    private View panel;
    private EditText urlEdit;
    private LinearLayout sitesBox;
    private TextView zoomLabel;

    // 边缘滑动手势
    private float touchStartX, touchStartY;
    private boolean edgeStart = false;
    private static final int EDGE_DP = 28;
    private static final int SLIDE_DP = 90;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREF, Context.MODE_PRIVATE);

        // 全屏：去掉状态栏/导航栏占用，内容延伸到刘海区域
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);
        setContentView(root);

        // Android 10+：将右边缘一段区域设为「系统手势排除区」，
        // 全面屏手势（右缘内滑=返回）不再拦截这段区域，边缘滑动可正常呼出设置。
        // 系统限制单条边缘最多生效 200dp，故取屏幕垂直中部 200dp 高度的一段。
        // 通过布局监听设置（不在 insets 派发中调用，避免个别 ROM 触发 insets 循环）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            root.addOnLayoutChangeListener(
                    (v, l, t, r, b, ol, ot, or2, ob2) -> applyGestureExclusion());
            root.post(this::applyGestureExclusion);
        }

        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setupWebView();

        buildPanel();
        web.loadUrl(prefs.getString(KEY_URL, DEFAULT_URL));
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    /** 设置系统手势排除区（带防重入与异常兜底） */
    private Rect lastExclusionZone;

    private void applyGestureExclusion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        try {
            int w = root.getWidth(), h = root.getHeight();
            if (w <= 0 || h <= 0) return;
            int band = dp(28);
            int length = Math.min(dp(200), h);
            int top = Math.max(0, h / 2 - length / 2);
            Rect zone = new Rect(w - band, top, w, top + length);
            if (zone.equals(lastExclusionZone)) return;   // 区域没变不重复设置，防 insets 循环
            lastExclusionZone = zone;
            root.setSystemGestureExclusionRects(Collections.singletonList(zone));
        } catch (Exception ignored) {
            // 个别 ROM 拒绝设置时保证启动不受影响，只是退回无排除区状态
        }
    }

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        // 混合内容（http 的 NAS 站）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        // 桌面 UA（可切换）
        applyUA();
        applyZoom();

        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                v.loadUrl(url);
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setVisibility(View.GONE);
                // 隐藏面板
                if (panel != null) panel.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }
        });

        // 长按/触摸交给 WebView，边缘滑动单独在 dispatchTouchEvent 处理
    }

    private void applyUA() {
        WebSettings s = web.getSettings();
        boolean desktop = prefs.getBoolean(KEY_UA, false);
        String ua = desktop
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                : "Mozilla/5.0 (Linux; Android 13; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
        s.setUserAgentString(ua);
    }

    private void applyZoom() {
        int z = prefs.getInt(KEY_ZOOM, 100);
        web.setInitialScale(z); // 仅对首次加载生效，后续用文本缩放
        web.getSettings().setTextZoom(z);
    }

    /** 边缘滑动检测：从右边缘向左滑呼出设置 */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int x = (int) ev.getX();
        int y = (int) ev.getY();
        int w = root.getWidth();
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            touchStartX = ev.getX();
            touchStartY = ev.getY();
            edgeStart = (w - x) <= dp(EDGE_DP) && y > dp(60);
        } else if (ev.getAction() == MotionEvent.ACTION_CANCEL && edgeStart) {
            // 被系统手势或其他组件劫持时复位，避免残留状态影响下一次滑动
            edgeStart = false;
        } else if (ev.getAction() == MotionEvent.ACTION_UP && edgeStart) {
            float dx = x - touchStartX;
            float dy = y - touchStartY;
            if (dx < -dp(SLIDE_DP) && Math.abs(dy) < dp(120)) {
                openPanel();
                edgeStart = false;
                return true;
            }
            edgeStart = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        web.setVisibility(View.VISIBLE);
        if (customCallback != null) {
            try { customCallback.onCustomViewHidden(); } catch (Exception ignored) {}
            customCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
        } else if (panel != null && panel.getVisibility() == View.VISIBLE) {
            panel.setVisibility(View.GONE);
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /* ---------------- 设置面板 ---------------- */

    private void buildPanel() {
        panel = new View(this); // 占位，下面用 ScrollView 覆盖
        // 半透明遮罩 + 卡片
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#99000000"));
        overlay.setVisibility(View.GONE);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> overlay.setVisibility(View.GONE));
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel = overlay;

        // 右侧卡片
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.parseColor("#F7F7FA"));
        card.setPadding(dp(18), dp(20), dp(18), dp(20));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
                dp(310), ViewGroup.LayoutParams.MATCH_PARENT);
        cp.gravity = Gravity.END;
        card.setLayoutParams(cp);
        overlay.addView(card);

        TextView title = new TextView(this);
        title.setText("fish 设置");
        title.setTextSize(18);
        title.setTextColor(TEXT);
        title.setPadding(0, 0, 0, dp(4));
        card.addView(title);
        TextView hint = new TextView(this);
        hint.setText("从右边缘左滑呼出 · 点击遮罩关闭");
        hint.setTextSize(11);
        hint.setTextColor(SUB);
        hint.setPadding(0, 0, 0, dp(14));
        card.addView(hint);

        // 网址
        TextView l1 = label("网址");
        card.addView(l1);
        urlEdit = new EditText(this);
        urlEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlEdit.setText(prefs.getString(KEY_URL, DEFAULT_URL));
        urlEdit.setBackgroundColor(Color.WHITE);
        urlEdit.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.addView(urlEdit);
        Button go = btn("打开网址");
        go.setOnClickListener(v -> {
            String u = urlEdit.getText().toString().trim();
            if (!u.startsWith("http")) u = "http://" + u;
            prefs.edit().putString(KEY_URL, u).apply();
            web.loadUrl(u);
            overlay.setVisibility(View.GONE);
        });
        card.addView(go);

        // 常用站点
        card.addView(label("常用站点"));
        sitesBox = new LinearLayout(this);
        sitesBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(sitesBox);
        renderSites();

        Button addSite = btn("＋ 添加当前网址到常用");
        addSite.setOnClickListener(v -> {
            String u = urlEdit.getText().toString().trim();
            if (u.isEmpty()) u = web.getUrl();
            if (u == null || u.isEmpty()) return;
            String sites = prefs.getString(KEY_SITES, "");
            if (!sites.contains(u)) {
                sites = sites.isEmpty() ? u : sites + "\n" + u;
                prefs.edit().putString(KEY_SITES, sites).apply();
                renderSites();
                Toast.makeText(this, "已添加", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "已存在", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(addSite);

        // 缩放
        card.addView(label("页面缩放"));
        LinearLayout zoomRow = new LinearLayout(this);
        zoomRow.setOrientation(LinearLayout.HORIZONTAL);
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = btn("－");
        minus.setLayoutParams(new LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT));
        zoomLabel = new TextView(this);
        zoomLabel.setTextColor(BLUE);
        zoomLabel.setTextSize(14);
        zoomLabel.setGravity(Gravity.CENTER);
        zoomLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button plus = btn("＋");
        plus.setLayoutParams(new LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT));
        updateZoomLabel();
        minus.setOnClickListener(v -> changeZoom(-10));
        plus.setOnClickListener(v -> changeZoom(10));
        zoomRow.addView(minus); zoomRow.addView(zoomLabel); zoomRow.addView(plus);
        card.addView(zoomRow);

        // 桌面 UA 切换
        Button uaBtn = btn("切换 UA（当前：" + (prefs.getBoolean(KEY_UA, false) ? "桌面" : "手机") + "）");
        uaBtn.setOnClickListener(v -> {
            boolean d = !prefs.getBoolean(KEY_UA, false);
            prefs.edit().putBoolean(KEY_UA, d).apply();
            applyUA();
            web.reload();
            uaBtn.setText("切换 UA（当前：" + (d ? "桌面" : "手机") + "）");
        });
        card.addView(uaBtn);

        // 清缓存
        Button clear = btn("清除缓存并刷新");
        clear.setOnClickListener(v -> {
            web.clearCache(true);
            web.reload();
            Toast.makeText(this, "缓存已清除", Toast.LENGTH_SHORT).show();
        });
        card.addView(clear);

        // 关于
        TextView about = new TextView(this);
        about.setText("fish for Android · 全屏网页容器\n默认首页 baidu.com，网址与站点自己添加");
        about.setTextSize(10);
        about.setTextColor(SUB);
        about.setPadding(0, dp(16), 0, dp(8));
        card.addView(about);

        // 用 ScrollView 包住卡片，防止小屏溢出
        ScrollView scroller = new ScrollView(this);
        overlay.removeView(card);   // 必须先从原 parent 移除，否则 addView 抛 IllegalStateException 崩溃
        scroller.addView(card);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                dp(310), ViewGroup.LayoutParams.MATCH_PARENT);
        sp.gravity = Gravity.END;
        scroller.setLayoutParams(sp);
        overlay.addView(scroller);
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(SUB);
        t.setPadding(0, dp(12), 0, dp(6));
        return t;
    }

    private Button btn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(BLUE);
        b.setAllCaps(false);
        return b;
    }

    private void updateZoomLabel() {
        if (zoomLabel != null) zoomLabel.setText(prefs.getInt(KEY_ZOOM, 100) + "%");
    }

    private void changeZoom(int delta) {
        int z = prefs.getInt(KEY_ZOOM, 100) + delta;
        z = Math.max(30, Math.min(250, z));
        prefs.edit().putInt(KEY_ZOOM, z).apply();
        web.getSettings().setTextZoom(z);
        updateZoomLabel();
    }

    private void openPanel() {
        if (panel != null) {
            panel.setVisibility(View.VISIBLE);
            urlEdit.setText(web.getUrl());
        }
    }

    private void renderSites() {
        sitesBox.removeAllViews();
        String sites = prefs.getString(KEY_SITES, "");
        if (sites.trim().isEmpty()) {
            TextView t = new TextView(this);
            t.setText("（暂无，点下方按钮添加）");
            t.setTextSize(11);
            t.setTextColor(SUB);
            sitesBox.addView(t);
            return;
        }
        for (String u : sites.split("\n")) {
            u = u.trim();
            if (u.isEmpty()) continue;
            final String url = u;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            name.setText(u.replaceFirst("^https?://", ""));
            name.setTextSize(12);
            name.setTextColor(TEXT);
            name.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button open = btn("打开");
            open.setBackgroundColor(CARD);
            open.setTextColor(BLUE);
            open.setOnClickListener(v -> {
                prefs.edit().putString(KEY_URL, url).apply();
                web.loadUrl(url);
                panel.setVisibility(View.GONE);
            });
            Button del = btn("×");
            del.setBackgroundColor(CARD);
            del.setTextColor(Color.parseColor("#FF3B30"));
            del.setOnClickListener(v -> {
                String cur = prefs.getString(KEY_SITES, "");
                String rest = cur.replace(url, "").replaceAll("\n+", "\n").trim();
                prefs.edit().putString(KEY_SITES, rest).apply();
                renderSites();
            });
            row.addView(name); row.addView(open); row.addView(del);
            sitesBox.addView(row);
        }
    }
}
