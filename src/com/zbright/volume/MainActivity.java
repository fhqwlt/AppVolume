package com.zbright.volume;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** 分应用音量：主界面（纯代码构建，深浅主题可切）。 */
public class MainActivity extends Activity {

    // ── 主题 ──
    private boolean dark = true;
    private int cText, cSub, cLine, cFill, cStroke, cAcc, cHint, cOk, cBad, cBgTop, cBgBot, cChip;

    private LinearLayout root;
    private LinearLayout container;
    private TextView tvEmpty, tvCount, tvAccBadge, tvUseBadge;
    private TextView btnAcc, btnUse;
    private Switch sw;
    private AudioManager am;
    private int maxVol;

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void loadTheme() {
        SharedPreferences sp = getSharedPreferences("cfg", MODE_PRIVATE);
        dark = sp.getBoolean("dark", true);
        if (dark) {
            cText = 0xFFE9F0F8; cSub = 0xFF8C99AB; cLine = 0x1AFFFFFF;
            cFill = 0x14FFFFFF; cStroke = 0x2BFFFFFF; cAcc = 0xFF5B9BFF;
            cHint = 0xFF6C7A8C; cOk = 0xFF4ED8A0; cBad = 0xFFFF8A80;
            cBgTop = 0xFF0B1017; cBgBot = 0xFF121A26; cChip = 0x1FFFFFFF;
        } else {
            cText = 0xFF16202B; cSub = 0xFF5D6B7A; cLine = 0x12000000;
            cFill = 0xCCFFFFFF; cStroke = 0x1F000000; cAcc = 0xFF2F7BEA;
            cHint = 0xFF9AA6B5; cOk = 0xFF13966A; cBad = 0xFFC62828;
            cBgTop = 0xFFF7F9FC; cBgBot = 0xFFE6ECF4; cChip = 0xF2FFFFFF;
        }
    }

    private GradientDrawable glass(int fill, int stroke, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(r));
        g.setStroke(dp(1), stroke);
        return g;
    }

    private Drawable ripple(int fill, int stroke, float r, int press) {
        Drawable base = glass(fill, stroke, r);
        return new RippleDrawable(ColorStateList.valueOf(press), base, null);
    }

    private GradientDrawable bgGrad() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{cBgTop, cBgBot});
        return g;
    }

    private TextView label(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return t;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** 小胶囊按钮（描边） */
    private TextView chip(String text, int color) {
        TextView t = label(text, 11.5f, color, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setBackground(ripple(cFill, cStroke, 20f, dark ? 0x33FFFFFF : 0x1A000000));
        return t;
    }

    @Override
    protected void onCreate(Bundle b) {
        boolean pre = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("dark", true);
        setTheme(pre ? R.style.AppThemeDark : R.style.AppTheme);
        super.onCreate(b);
        loadTheme();

        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);

        root = col();
        root.setBackground(bgGrad());
        root.setFitsSystemWindows(true);

        // ── 顶栏 ──
        LinearLayout head = row();
        head.setPadding(dp(20), dp(20), dp(16), dp(10));

        LinearLayout ht = col();
        ht.addView(label("分应用音量", 23f, cText, true));
        TextView sub = label("每个应用一档媒体音量，切过去自动套用", 12f, cSub, false);
        sub.setPadding(0, dp(4), 0, 0);
        ht.addView(sub);
        head.addView(ht, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnSet = chip("设置", cText);
        btnSet.setPadding(dp(14), dp(7), dp(14), dp(7));
        btnSet.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        head.addView(btnSet);
        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ── 内容 ──
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(dp(16), dp(4), dp(16), dp(24));

        body.addView(statusCard());
        body.addView(gap(10));
        body.addView(switchCard());
        body.addView(gap(10));

        // 添加应用
        TextView add = label("＋　添加要管理的应用", 14f, 0xFFFFFFFF, true);
        add.setGravity(Gravity.CENTER);
        add.setPadding(0, dp(14), 0, dp(14));
        add.setBackground(ripple(dark ? 0xFF2E6BD6 : 0xFF2F7BEA,
                dark ? 0x4D7FB4FF : 0xFF2F7BEA, 14f, 0x55FFFFFF));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppPickerActivity.class));
            }
        });
        body.addView(add);

        tvCount = label("已管理", 12.5f, cSub, false);
        tvCount.setPadding(dp(4), dp(20), dp(4), dp(8));
        body.addView(tvCount);

        container = col();
        body.addView(container);

        tvEmpty = label("还没有添加应用。点上面的按钮选几个常用的，比如抖音、微信。",
                13f, cHint, false);
        tvEmpty.setPadding(dp(6), dp(8), dp(6), dp(8));
        tvEmpty.setLineSpacing(dp(3), 1f);
        body.addView(tvEmpty);

        TextView note = label("媒体音量在系统里只有一条，本应用通过「记住每个应用的值、切换时写回」来模拟独立音量。"
                + "两个应用同时出声时会互相影响，这是安卓自身的限制。", 11.5f, cHint, false);
        note.setPadding(dp(4), dp(18), dp(4), 0);
        note.setLineSpacing(dp(3), 1f);
        body.addView(note);

        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        applySystemBars();
    }

    private void applySystemBars() {
        try {
            getWindow().setStatusBarColor(cBgTop);
            getWindow().setNavigationBarColor(cBgBot);
            View dv = getWindow().getDecorView();
            if (Build.VERSION.SDK_INT >= 23) {
                int f = dv.getSystemUiVisibility();
                if (dark) {
                    f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                } else {
                    f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    if (dark) {
                        f &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                }
                dv.setSystemUiVisibility(f);
            }
        } catch (Throwable ignored) {
        }
    }

    private View gap(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    /** 卡片的统一外壳 */
    private LinearLayout card() {
        LinearLayout c = col();
        c.setBackground(glass(cFill, cStroke, 16f));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }

    private View statusCard() {
        LinearLayout c = card();

        // 第一行：无障碍
        LinearLayout r1 = row();
        LinearLayout t1 = col();
        t1.addView(label("无障碍服务", 14f, cText, true));
        TextView d1 = label("用来判断前台是哪个应用", 11.5f, cHint, false);
        d1.setPadding(0, dp(3), 0, 0);
        t1.addView(d1);
        r1.addView(t1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvAccBadge = label("未开启", 11.5f, cBad, false);
        tvAccBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        r1.addView(tvAccBadge);
        btnAcc = chip("去开启", cText);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.leftMargin = dp(8);
        r1.addView(btnAcc, lp1);
        btnAcc.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Throwable ignored) {
                }
            }
        });
        c.addView(r1);

        // 分割线
        View line = new View(this);
        line.setBackgroundColor(cLine);
        LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lpl.topMargin = dp(12);
        lpl.bottomMargin = dp(12);
        c.addView(line, lpl);

        // 第二行：使用情况
        LinearLayout r2 = row();
        LinearLayout t2 = col();
        t2.addView(label("前台应用识别", 14f, cText, true));
        TextView d2 = label("「使用情况访问」权限，安卓 5 以上必需", 11.5f, cHint, false);
        d2.setPadding(0, dp(3), 0, 0);
        t2.addView(d2);
        r2.addView(t2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvUseBadge = label("未开启", 11.5f, cBad, false);
        tvUseBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        r2.addView(tvUseBadge);
        btnUse = chip("去开启", cText);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.leftMargin = dp(8);
        r2.addView(btnUse, lp2);
        btnUse.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                } catch (Throwable t) {
                    try {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
        c.addView(r2);

        // 诊断
        TextView diag = label("最近：" + VolumeStore.getDiag(this), 11f, cHint, false);
        diag.setPadding(0, dp(12), 0, 0);
        diag.setSingleLine(true);
        diag.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(diag);
        return c;
    }

    private View switchCard() {
        LinearLayout c = card();
        LinearLayout r = row();
        LinearLayout t = col();
        t.addView(label("启用自动套用", 14f, cText, true));
        TextView d = label("关掉后只记录不写回，系统音量不再被改动", 11.5f, cHint, false);
        d.setPadding(0, dp(3), 0, 0);
        d.setLineSpacing(dp(2), 1f);
        t.addView(d);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sw = new Switch(this);
        sw.setShowText(false);
        if (Build.VERSION.SDK_INT >= 21) {
            sw.setThumbTintList(ColorStateList.valueOf(cAcc));
            sw.setTrackTintList(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x332F7BEA));
        }
        LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lps.leftMargin = dp(10);
        r.addView(sw, lps);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                VolumeStore.setEnabled(MainActivity.this, isChecked);
            }
        });
        c.addView(r);
        return c;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置页切了主题回来：重建一次，否则界面还是旧配色
        boolean want = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("dark", true);
        if (want != dark) {
            recreate();
            return;
        }
        boolean acc = isAccessibilityOn();
        boolean usage = hasUsageAccess();

        badge(tvAccBadge, acc);
        badge(tvUseBadge, usage);
        btnAcc.setText(acc ? "查看" : "去开启");
        btnUse.setText(usage ? "查看" : "去开启");

        sw.setChecked(VolumeStore.isEnabled(this));
        rebuild();
    }

    private void badge(TextView tv, boolean ok) {
        tv.setText(ok ? "已开启" : "未开启");
        tv.setTextColor(ok ? cOk : cBad);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setColor(ok ? (dark ? 0x1F4ED8A0 : 0x1A13966A) : (dark ? 0x1FFF8A80 : 0x1AC62828));
        tv.setBackground(g);
    }

    private boolean hasUsageAccess() {
        try {
            android.app.AppOpsManager aom =
                    (android.app.AppOpsManager) getSystemService(APP_OPS_SERVICE);
            int mode = aom.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
            return mode == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean isAccessibilityOn() {
        if (VolumeService.peek() != null) return true;
        try {
            ComponentName cn = new ComponentName(this, VolumeService.class);
            String v = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (v == null) return false;
            String lower = v.toLowerCase();
            return lower.contains(cn.flattenToString().toLowerCase())
                    || lower.contains(cn.flattenToShortString().toLowerCase());
        } catch (Throwable t) {
            return false;
        }
    }

    private void rebuild() {
        container.removeAllViews();
        Set<String> managed = VolumeStore.managed(this);
        tvCount.setText(managed.isEmpty() ? "已管理" : ("已管理 · " + managed.size() + " 个应用"));
        if (managed.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        final PackageManager pm = getPackageManager();
        final java.text.Collator collator = java.text.Collator.getInstance(java.util.Locale.CHINA);
        List<String> pkgs = new ArrayList<String>(managed);
        Collections.sort(pkgs, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return collator.compare(labelOf(pm, a), labelOf(pm, b));
            }
        });

        for (final String pkg : pkgs) {
            container.addView(appCard(pm, pkg));
        }
    }

    private View appCard(final PackageManager pm, final String pkg) {
        LinearLayout card = col();
        card.setBackground(glass(cFill, cStroke, 16f));
        card.setPadding(dp(14), dp(12), dp(12), dp(10));
        LinearLayout.LayoutParams lpc = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpc.bottomMargin = dp(10);
        card.setLayoutParams(lpc);

        LinearLayout top = row();
        ImageView icon = new ImageView(this);
        Drawable d = iconOf(pm, pkg);
        if (d != null) icon.setImageDrawable(d);
        LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(dp(40), dp(40));
        lpi.rightMargin = dp(12);
        top.addView(icon, lpi);

        LinearLayout mid = col();
        LinearLayout nameRow = row();
        TextView name = label(labelOf(pm, pkg), 14.5f, cText, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView value = label("0", 13f, cSub, true);
        value.setPadding(dp(8), 0, dp(2), 0);
        nameRow.addView(value);
        mid.addView(nameRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final SeekBar bar = new SeekBar(this);
        bar.setSplitTrack(false);
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setProgressTintList(ColorStateList.valueOf(cAcc));
            bar.setThumbTintList(ColorStateList.valueOf(cAcc));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000000));
        }
        bar.setPadding(dp(2), dp(6), dp(2), dp(2));
        mid.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        top.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView lock = label("", 11.5f, cText, false);
        lock.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpk = new LinearLayout.LayoutParams(dp(50), dp(30));
        lpk.leftMargin = dp(10);
        top.addView(lock, lpk);

        final boolean locked = VolumeStore.isLocked(this, pkg);
        paintLock(lock, locked);
        lock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = !VolumeStore.isLocked(MainActivity.this, pkg);
                VolumeStore.setLocked(MainActivity.this, pkg, now);
                paintLock(lock, now);
                VolumeService svc = VolumeService.peek();
                if (svc != null) svc.onLockChanged(pkg, now);
                Toast.makeText(MainActivity.this,
                        (now ? "已锁定：始终用这里的值 " : "已解锁：记住上次的值 ")
                                + labelOf(getPackageManager(), pkg),
                        Toast.LENGTH_SHORT).show();
            }
        });

        card.addView(top);

        int v = VolumeStore.getVolume(this, pkg, am.getStreamVolume(AudioManager.STREAM_MUSIC));
        if (v > maxVol) v = maxVol;
        if (v < 0) v = 0;
        bar.setMax(maxVol);
        bar.setProgress(v);
        value.setText(String.valueOf(v));

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                VolumeStore.setVolume(MainActivity.this, pkg, progress);
                value.setText(String.valueOf(progress));
                VolumeService svc = VolumeService.peek();
                if (svc != null) svc.onManualChange(pkg, progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        return card;
    }

    private void paintLock(TextView t, boolean locked) {
        t.setText(locked ? "锁定" : "跟随");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        if (locked) {
            g.setColor(dark ? 0x335B9BFF : 0x1F2F7BEA);
            g.setStroke(dp(1), dark ? 0x995B9BFF : 0xFF2F7BEA);
            t.setTextColor(cAcc);
        } else {
            g.setColor(dark ? 0x0FFFFFFF : 0x0D000000);
            g.setStroke(dp(1), cStroke);
            t.setTextColor(cHint);
        }
        t.setBackground(g);
    }

    private String labelOf(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    private Drawable iconOf(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationIcon(pkg);
        } catch (Throwable t) {
            return null;
        }
    }
}
