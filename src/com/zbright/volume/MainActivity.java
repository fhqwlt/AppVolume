package com.zbright.volume;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private TextView tvStatus;
    private TextView tvEmpty;
    private LinearLayout container;
    private Switch sw;
    private AudioManager am;
    private int maxVol;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);

        tvStatus = (TextView) findViewById(R.id.tvStatus);
        tvEmpty = (TextView) findViewById(R.id.tvEmpty);
        container = (LinearLayout) findViewById(R.id.container);
        sw = (Switch) findViewById(R.id.swEnabled);
        Button btnAcc = (Button) findViewById(R.id.btnAcc);
        Button btnUsage = (Button) findViewById(R.id.btnUsage);
        Button btnAdd = (Button) findViewById(R.id.btnAdd);

        btnAcc.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Throwable ignored) {
                }
            }
        });

        btnUsage.setOnClickListener(new View.OnClickListener() {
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

        btnAdd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppPickerActivity.class));
            }
        });

        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                VolumeStore.setEnabled(MainActivity.this, isChecked);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean acc = isAccessibilityOn();
        boolean usage = hasUsageAccess();
        tvStatus.setText((acc ? "无障碍服务：已开启" : "无障碍服务：未开启")
                + (usage ? "　|　前台识别权限：已开启" : "　|　前台识别权限：未开启")
                + "\n最近：" + VolumeStore.getDiag(this));
        tvStatus.setTextColor(acc && usage ? 0xFF2E7D32 : 0xFFC62828);

        sw.setChecked(VolumeStore.isEnabled(this));
        rebuild();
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
        if (managed.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        final PackageManager pm = getPackageManager();
        final java.text.Collator collator = java.text.Collator.getInstance(java.util.Locale.CHINA);
        List<String> pkgs = new ArrayList<>(managed);
        Collections.sort(pkgs, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return collator.compare(labelOf(pm, a), labelOf(pm, b));
            }
        });

        for (final String pkg : pkgs) {
            View row = LayoutInflater.from(this).inflate(R.layout.item_app, container, false);
            ImageView icon = (ImageView) row.findViewById(R.id.icon);
            TextView name = (TextView) row.findViewById(R.id.name);
            SeekBar bar = (SeekBar) row.findViewById(R.id.bar);
            TextView value = (TextView) row.findViewById(R.id.value);

            name.setText(labelOf(pm, pkg));
            Drawable d = iconOf(pm, pkg);
            if (d != null) icon.setImageDrawable(d);

            int v = VolumeStore.getVolume(this, pkg, am.getStreamVolume(AudioManager.STREAM_MUSIC));
            if (v > maxVol) v = maxVol;
            bar.setMax(maxVol);
            bar.setProgress(v);
            value.setText(String.valueOf(v));

            final TextView lock = (TextView) row.findViewById(R.id.lock);
            final boolean locked = VolumeStore.isLocked(this, pkg);
            lock.setText(locked ? "🔒" : "🔓");
            lock.setAlpha(locked ? 1f : 0.4f);
            lock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean now = !VolumeStore.isLocked(MainActivity.this, pkg);
                    VolumeStore.setLocked(MainActivity.this, pkg, now);
                    lock.setText(now ? "🔒" : "🔓");
                    lock.setAlpha(now ? 1f : 0.4f);
                    VolumeService svc = VolumeService.peek();
                    if (svc != null) svc.onLockChanged(pkg, now);
                    Toast.makeText(MainActivity.this,
                            (now ? "已锁定（固定按这里的值启动） " : "已解锁（恢复记住上次） ")
                                    + labelOf(getPackageManager(), pkg),
                            Toast.LENGTH_SHORT).show();
                }
            });

            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    VolumeStore.setVolume(MainActivity.this, pkg, progress);
                    View parent = (View) seekBar.getParent().getParent();
                    TextView tv = (TextView) parent.findViewById(R.id.value);
                    if (tv != null) tv.setText(String.valueOf(progress));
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

            container.addView(row);
        }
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
