package com.zbright.volume;

import android.graphics.drawable.Drawable;

public class AppEntry {
    public final String pkg;
    public final String label;
    public final Drawable icon;

    public AppEntry(String pkg, String label, Drawable icon) {
        this.pkg = pkg;
        this.label = label;
        this.icon = icon;
    }
}
