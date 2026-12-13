package com.zbright.volume;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageButton;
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

public class AppPickerActivity extends Activity {

    private final List<AppEntry> apps = new ArrayList<>();
    private Set<String> managed;
    private AudioManager am;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_picker);

        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        managed = VolumeStore.managed(this);
        loadApps();

        ListView lv = (ListView) findViewById(R.id.list);
        lv.setAdapter(new PickerAdapter());
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, AppEntry> map = new LinkedHashMap<>();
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
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(AppPickerActivity.this)
                        .inflate(R.layout.item_pick, parent, false);
            }
            final AppEntry e = apps.get(position);
            AppEntry tag = (AppEntry) row.getTag();
            if (tag == null || !tag.pkg.equals(e.pkg)) {
                ImageButton icon = (ImageButton) row.findViewById(R.id.icon);
                TextView name = (TextView) row.findViewById(R.id.name);
                if (e.icon != null) icon.setImageDrawable(e.icon);
                name.setText(e.label);
            }
            row.setTag(e);

            CheckBox cb = (CheckBox) row.findViewById(R.id.check);
            cb.setOnCheckedChangeListener(null);
            cb.setChecked(managed.contains(e.pkg));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (isChecked) {
                        managed.add(e.pkg);
                        if (VolumeStore.getVolume(AppPickerActivity.this, e.pkg, -1) < 0) {
                            VolumeStore.setVolume(AppPickerActivity.this, e.pkg,
                                    am.getStreamVolume(AudioManager.STREAM_MUSIC));
                        }
                    } else {
                        managed.remove(e.pkg);
                    }
                    VolumeStore.setManaged(AppPickerActivity.this, managed);
                }
            });

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CheckBox c = (CheckBox) v.findViewById(R.id.check);
                    c.setChecked(!c.isChecked());
                }
            });

            return row;
        }
    }
}
