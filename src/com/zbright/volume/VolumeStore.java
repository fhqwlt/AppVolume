package com.zbright.volume;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** 每个应用的媒体音量档案 + 总开关。 */
public final class VolumeStore {

    private static final String PREF = "app_volume";
    private static final String K_ENABLED = "enabled";
    private static final String K_MANAGED = "managed";
    private static final String K_VOL = "v_";

    private VolumeStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context c) {
        return sp(c).getBoolean(K_ENABLED, true);
    }

    public static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean(K_ENABLED, v).apply();
    }

    public static Set<String> managed(Context c) {
        return new HashSet<>(sp(c).getStringSet(K_MANAGED, Collections.<String>emptySet()));
    }

    public static void setManaged(Context c, Set<String> s) {
        sp(c).edit().putStringSet(K_MANAGED, new HashSet<>(s)).apply();
    }

    public static boolean isManaged(Context c, String pkg) {
        return sp(c).getStringSet(K_MANAGED, Collections.<String>emptySet()).contains(pkg);
    }

    /** 没有档案时返回 def */
    public static int getVolume(Context c, String pkg, int def) {
        return sp(c).getInt(K_VOL + pkg, def);
    }

    public static void setVolume(Context c, String pkg, int v) {
        sp(c).edit().putInt(K_VOL + pkg, v).apply();
    }

    /** 诊断信息，显示在主界面，用来确认事件是否到达 */
    public static void setDiag(Context c, String s) {
        sp(c).edit().putString("diag", s).apply();
    }

    public static String getDiag(Context c) {
        return sp(c).getString("diag", "无记录");
    }
}
