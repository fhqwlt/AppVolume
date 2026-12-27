package com.zbright.volume;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 选择要管理的应用：代码构建，跟随主题，带搜索。 */
public class AppPickerActivity extends Activity {

    private boolean dark = true;
    private int cText, cSub, cLine, cFill, cStroke, cAcc, cHint, cBgTop, cBgBot;

    private final List<AppEntry> apps = new ArrayList<AppEntry>();
    private final List<AppEntry> show = new ArrayList<AppEntry>();
    private Set<String> managed;
    private AudioManager am;
    private PickerAdapter adapter;

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void loadTheme() {
        dark = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("dark", true);
        if (dark) {
            cText = 0xFFE9F0F8; cSub = 0xFF8C99AB; cLine = 0x1AFFFFFF;
            cFill = 0x14FFFFFF; cStroke = 0x2BFFFFFF; cAcc = 0xFF5B9BFF;
            cHint = 0xFF6C7A8C; cBgTop = 0xFF0B1017; cBgBot = 0xFF121A26;
        } else {
            cText = 0xFF16202B; cSub = 0xFF5D6B7A; cLine = 0x12000000;
            cFill = 0xCCFFFFFF; cStroke = 0x1F000000; cAcc = 0xFF2F7BEA;
            cHint = 0xFF9AA6B5; cBgTop = 0xFFF7F9FC; cBgBot = 0xFFE6ECF4;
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
        return new RippleDrawable(ColorStateList.valueOf(press), glass(fill, stroke, r), null);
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

    @Override
    protected void onCreate(Bundle b) {
        setTheme(getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("dark", true)
                ? R.style.AppThemeDark : R.style.AppTheme);
        super.onCreate(b);
        loadTheme();
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        managed = VolumeStore.managed(this);
        loadApps();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{cBgTop, cBgBot}));
        root.setFitsSystemWindows(true);

        // 顶栏
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(6));

        TextView back = label("‹", 26f, cText, false);
        back.setGravity(Gravity.CENTER);
        back.setBackground(ripple(cFill, cStroke, 12f, dark ? 0x33FFFFFF : 0x1A000000));
        head.addView(back, new LinearLayout.LayoutParams(dp(38), dp(38)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        TextView title = label("选择应用", 18f, cText, true);
        LinearLayout.LayoutParams lpt = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpt.leftMargin = dp(12);
        head.addView(title, lpt);

        TextView done = label("完成", 13.5f, 0xFFFFFFFF, true);
        done.setGravity(Gravity.CENTER);
        done.setPadding(dp(16), dp(8), dp(16), dp(8));
        done.setBackground(ripple(cAcc, cAcc, 12f, 0x55FFFFFF));
        head.addView(done);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(head);

        // 搜索
        EditText search = new EditText(this);
        search.setHint("搜索应用名");
        search.setHintTextColor(cHint);
        search.setTextColor(cText);
        search.setTextSize(14f);
        search.setSingleLine(true);
        search.setBackground(glass(cFill, cStroke, 12f));
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lps.leftMargin = dp(16);
        lps.rightMargin = dp(16);
        lps.topMargin = dp(6);
        lps.bottomMargin = dp(8);
        root.addView(search, lps);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                filter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setPadding(dp(12), 0, dp(12), dp(12));
        lv.setClipToPadding(false);
        lv.setVerticalScrollBarEnabled(false);
        adapter = new PickerAdapter();
        lv.setAdapter(adapter);
        root.addView(lv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        filter("");

        try {
            getWindow().setStatusBarColor(cBgTop);
            getWindow().setNavigationBarColor(cBgBot);
            View dv = getWindow().getDecorView();
            int f = dv.getSystemUiVisibility();
            if (!dark && android.os.Build.VERSION.SDK_INT >= 23) {
                f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            dv.setSystemUiVisibility(f);
        } catch (Throwable ignored) {
        }
    }

    private void filter(String q) {
        String k = q.trim().toLowerCase();
        show.clear();
        for (AppEntry e : apps) {
            if (k.isEmpty() || e.label.toLowerCase().contains(k)
                    || e.pkg.toLowerCase().contains(k)) {
                show.add(e);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, AppEntry> map = new LinkedHashMap<String, AppEntry>();
        try {
            List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
            for (ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(getPackageName())) continue;
                if (pkg.equals("com.android.settings")) continue;
                if (map.containsKey(pkg)) continue;
                String label = "";
                Drawable icon = null;
                try {
                    label = ri.loadLabel(pm).toString();
                    icon = ri.loadIcon(pm);
                } catch (Throwable ignored) {
                }
                if (label.isEmpty()) label = pkg;
                map.put(pkg, new AppEntry(pkg, label, icon));
            }
        } catch (Throwable ignored) {
        }

        apps.addAll(map.values());
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(apps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return collator.compare(a.label, b.label);
            }
        });
    }

    private class PickerAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return show.size();
        }

        @Override
        public Object getItem(int position) {
            return show.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final AppEntry e = show.get(position);

            LinearLayout row = new LinearLayout(AppPickerActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(10), dp(9));
            row.setBackground(ripple(0x00000000, 0x00000000, 12f,
                    dark ? 0x1AFFFFFF : 0x0F000000));

            ImageView icon = new ImageView(AppPickerActivity.this);
            if (e.icon != null) icon.setImageDrawable(e.icon);
            LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(dp(38), dp(38));
            lpi.rightMargin = dp(12);
            row.addView(icon, lpi);

            TextView name = label(e.label, 14.5f, cText, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView box = label("", 12f, 0xFFFFFFFF, true);
            box.setGravity(Gravity.CENTER);
            paintCheck(box, managed.contains(e.pkg));
            LinearLayout.LayoutParams lpc = new LinearLayout.LayoutParams(dp(22), dp(22));
            lpc.leftMargin = dp(10);
            row.addView(box, lpc);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggle(e, box);
                }
            });
            return row;
        }
    }

    private void toggle(AppEntry e, TextView box) {
        if (managed.contains(e.pkg)) {
            managed.remove(e.pkg);
        } else {
            managed.add(e.pkg);
            if (VolumeStore.getVolume(this, e.pkg, -1) < 0) {
                VolumeStore.setVolume(this, e.pkg,
                        am.getStreamVolume(AudioManager.STREAM_MUSIC));
            }
        }
        VolumeStore.setManaged(this, managed);
        paintCheck(box, managed.contains(e.pkg));
    }

    private void paintCheck(TextView box, boolean on) {
        if (on) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(cAcc);
            box.setBackground(g);
            box.setText("✓");
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(0x00000000);
            g.setStroke(dp(1.5f), dark ? 0x66FFFFFF : 0x55000000);
            box.setBackground(g);
            box.setText("");
        }
    }
}
