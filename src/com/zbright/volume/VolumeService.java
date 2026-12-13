package com.zbright.volume;

import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

/**
 * 只做两件事：
 *   1. 盯着前台应用，切到受管理的应用时把它上次的媒体音量写回去；
 *   2. 盯着全局媒体音量，把当前应用的新值记下来。
 *
 * 安卓的 STREAM_MUSIC 是所有应用共用的一条流，所以这是"换挡"而不是"并行"。
 *
 * 前台信号来源：UsageStatsManager.queryEvents() 里的 ACTIVITY_RESUMED。
 * 不用无障碍事件，因为部分 ROM（实测 Flyme）只绑定服务、不派发事件；
 * 也不用 AudioPlaybackCallback，因为非特权应用拿到的播放配置是脱敏的（uid/属性被抹掉）。
 */
public class VolumeService extends AccessibilityService {

    private static final String TAG = "AppVolume";

    private static volatile VolumeService instance;

    public static VolumeService peek() {
        return instance;
    }

    private AudioManager am;
    private UsageStatsManager usm;
    private String current;
    private String lastFg;
    private int lastVol = -1;
    private int tick;
    private int hb;
    private String lastNote = "";
    /** 用户手动调音量的冷却截止时间；这段时间内绝不写入，免得打断连续按键 */
    private long userActUntil;
    /** 我方写入后的抑制窗口，防止把回声当成用户操作 */
    private long selfWriteUntil;
    /** 冷却期间挂起的切换，等用户停手再执行 */
    private String pendingPkg;
    private final Set<String> ignore = new HashSet<>();
    /** 临时覆盖型界面（音量面板、通知栏）：出现时不改变音量归属 */
    private final Set<String> softIgnore = new HashSet<>();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            try {
                pollVolume();
                poll();
                hb++;
                if (hb % 5 == 0) writeHeartbeat();
            } catch (Throwable t) {
                VolumeStore.setDiag(VolumeService.this, "轮询异常 " + t.getClass().getSimpleName());
            }
            uiHandler.postDelayed(this, 700);
        }
    };

    private void writeHeartbeat() {
        VolumeStore.setDiag(this, "前台=" + (lastFg == null ? "?" : lastFg)
                + "\n档=" + (current == null ? "无" : current)
                + " 音量=" + readVolume()
                + (lastNote.length() == 0 ? "" : "\n" + lastNote));
    }

    /**
     * 记录用户改过的音量。
     * 不用 Settings 数据库监听：部分 ROM（实测 Flyme）把音量存在
     * volume_music_speaker 这类带设备后缀的键里，标准键不再同步。
     * 直接读 AudioManager 的内存值最可靠。
     */
    private void pollVolume() {
        int v = readVolume();
        if (lastVol < 0) {
            lastVol = v;
            return;
        }
        if (v == lastVol) return;
        long now = System.currentTimeMillis();
        int prev = lastVol;
        lastVol = v;
        if (now < selfWriteUntil) {
            // 是我方刚写入造成的回声，不当成用户操作
            return;
        }
        // 走到这里说明是用户在按音量键／拖系统音量条
        String key = current;
        userActUntil = now + 1500;
        if (key != null && VolumeStore.isLocked(this, key)) {
            // 锁定的应用：这一次手动调节照常生效、不抢你手上的音量键，
            // 但不写进档案——档案里的定值不动，下次进来还是那个值。
            lastNote = "锁定 " + key + "：临时调到 " + v + "，档案仍为 "
                    + VolumeStore.getVolume(this, key, v);
            writeHeartbeat();
            return;
        }
        if (key != null) {
            VolumeStore.setVolume(this, key, v);
            lastNote = "记账 " + key + "=" + v + "（手动）";
            writeHeartbeat();
        } else {
            lastNote = "手动调节 " + prev + "→" + v + "（无归属，不记账）";
        }
    }

    private void poll() {
        if (!VolumeStore.isEnabled(this)) {
            current = null;
            pendingPkg = null;
            return;
        }
        if (!hasUsagePermission()) {
            VolumeStore.setDiag(this, "缺少“使用情况访问权限”，请到设置里为本应用开启");
            return;
        }
        long now = System.currentTimeMillis();
        String fg = queryForeground();
        if (fg == null) return;
        if (!fg.equals(lastFg)) {
            lastFg = fg;
            if (softIgnore.contains(fg)) {
                // 音量面板/通知栏这类临时界面：保持原归属不变
                return;
            }
            if (ignore.contains(fg)) {
                // 桌面/系统界面/自家属"离开管理范围"
                current = null;
                pendingPkg = null;
                return;
            }
            switchTo(fg);
            return;
        }
        // 前台没变：若之前因用户在调音量而挂起了切换，等他停手再补上
        if (pendingPkg != null && now >= userActUntil) {
            String p = pendingPkg;
            pendingPkg = null;
            switchTo(p);
        }
    }

    public boolean hasUsagePermission() {
        try {
            AppOpsManager aom = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int mode = aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 最近一次 ACTIVITY_RESUMED 的包名；没有新事件时沿用上次结果 */
    private String queryForeground() {
        long now = System.currentTimeMillis();
        long from = now - (tick == 0 ? 60000L : 3000L);
        tick++;
        UsageEvents ev;
        try {
            ev = usm.queryEvents(from, now);
        } catch (Throwable t) {
            VolumeStore.setDiag(this, "查询失败 " + t.getClass().getSimpleName());
            return null;
        }
        if (ev == null) return lastFg;
        UsageEvents.Event e = new UsageEvents.Event();
        String pkg = null;
        long ts = -1;
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (e.getTimeStamp() >= ts) {
                    ts = e.getTimeStamp();
                    pkg = e.getPackageName();
                }
            }
        }
        return pkg != null ? pkg : lastFg;
    }

    /** 用户在任何地方改了媒体音量，都即时记到当前应用头上 */
    private final ContentObserver volObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            String key = current;
            if (key != null && !VolumeStore.isLocked(VolumeService.this, key)) {
                VolumeStore.setVolume(VolumeService.this, key, readVolume());
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        VolumeStore.setDiag(this, "服务已连接，等待前台信号");

        ignore.add("com.android.settings");
        ignore.add("com.android.incallui");
        ignore.add("com.android.server.telecom");
        ignore.add("com.android.permissioncontroller");
        ignore.add(getPackageName());
        // 音量面板住在 SystemUI 里，它挡在前面时不能把当前 App 的档位清掉，
        // 否则用户一按键就"失去归属"，那次调节就记不下来
        softIgnore.add("com.android.systemui");

        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(home, 0);
            if (ri != null && ri.activityInfo != null) {
                ignore.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {
        }

        try {
            String ime = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null) {
                int i = ime.indexOf('/');
                if (i > 0) ignore.add(ime.substring(0, i));
            }
        } catch (Throwable ignored) {
        }

        try {
            getContentResolver().registerContentObserver(
                    Settings.System.getUriFor("volume_music"), false, volObserver);
        } catch (Throwable ignored) {
        }

        tick = 0;
        uiHandler.post(pollTask);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 仅作补充：个别 ROM 会派发事件，收到就当一次即时刷新，不依赖它
        if (event == null) return;
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence cs = event.getPackageName();
        if (cs == null) return;
        String pkg = cs.toString();
        if (!VolumeStore.isEnabled(this)) return;
        if (ignore.contains(pkg)) {
            // 这里不能清 current：按音量键会弹出系统音量面板，
            // 清掉后紧接着的音量变化就记不到任何应用头上了。
            // 真正的"离开管理范围"由前台轮询判断。
            return;
        }
        if (VolumeStore.isManaged(this, pkg) && !pkg.equals(current)) {
            lastFg = pkg;
            switchTo(pkg);
        }
    }

    private void switchTo(String pkg) {
        if (!VolumeStore.isEnabled(this)) {
            current = null;
            return;
        }
        boolean managed = VolumeStore.isManaged(this, pkg);
        if (!managed) {
            // 不受管理的应用一律不碰，也不记账
            current = null;
            pendingPkg = null;
            return;
        }
        if (pkg.equals(current)) {
            pendingPkg = null;
            return;
        }
        if (System.currentTimeMillis() < userActUntil) {
            // 用户正在连着按音量键，这时候插一次写入会把他手上的连续调节打断。
            // 先挂起，等他停手（1.5 秒没动作）再套用。
            pendingPkg = pkg;
            VolumeStore.setDiag(this, "待切换 " + pkg + "（用户正在调节音量，暂停写入）");
            return;
        }
        pendingPkg = null;
        current = pkg;
        int saved = VolumeStore.getVolume(this, pkg, -1);
        if (saved < 0) {
            // 首次进入：以当前音量为它的初始档案
            VolumeStore.setVolume(this, pkg, readVolume());
            VolumeStore.setDiag(this, "前台 " + pkg + " 建档=" + readVolume());
            return;
        }
        VolumeStore.setDiag(this, "前台 " + pkg + " 套用=" + saved + " 原=" + readVolume());
        Log.d(TAG, "switch " + pkg + " saved=" + saved + " cur=" + readVolume());
        writeVolume(saved);
    }

    /** 管理界面拖动某个应用的音量条时调用 */
    public void onManualChange(String pkg, int v) {
        if (!VolumeStore.isEnabled(this)) return;
        if (pkg.equals(current)) {
            writeVolume(v);
        }
    }

    /** 管理界面打开/关掉某个应用的锁定时调用 */
    public void onLockChanged(String pkg, boolean locked) {
        if (locked) {
            int fixed = VolumeStore.getVolume(this, pkg, readVolume());
            if (pkg.equals(current)) writeVolume(fixed);
            VolumeStore.setDiag(this, "已锁定 " + pkg + " = " + fixed + "，之后每次进来都用这个值");
        } else {
            VolumeStore.setDiag(this, "已解锁 " + pkg + "，恢复为记住上次的值");
        }
    }

    private int readVolume() {
        try {
            return am.getStreamVolume(AudioManager.STREAM_MUSIC);
        } catch (Throwable t) {
            return 0;
        }
    }

    private void writeVolume(int v) {
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
            int after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            lastVol = after;
            // 给这次写入开一个抑制窗口，别把它误认成用户在按键
            selfWriteUntil = System.currentTimeMillis() + 500;
            Log.d(TAG, "write " + v + " -> " + after);
        } catch (Throwable t) {
            VolumeStore.setDiag(this, "写入失败 " + v + " " + t.getClass().getSimpleName());
            Log.w(TAG, "write fail " + v, t);
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        try {
            getContentResolver().unregisterContentObserver(volObserver);
        } catch (Throwable ignored) {
        }
        uiHandler.removeCallbacks(pollTask);
        current = null;
        lastFg = null;
        return super.onUnbind(intent);
    }
}
