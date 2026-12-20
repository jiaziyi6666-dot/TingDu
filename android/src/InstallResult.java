package study.tingdu.reader;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.*;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Callback and transport for a user-confirmed Android self-update. */
public final class InstallResult extends BroadcastReceiver {
    private static final String ACTION = "study.tingdu.reader.UPDATE_RESULT.";
    static final String SESSION = "activeSession";
    static final String NOTE = "installNote";
    static final String RECEIPT = "signedReceipt";
    static final String MIME = "application/vnd.android.package-archive";

    static SharedPreferences journal(Context ctx) {
        return ctx.getSharedPreferences("install-state", Context.MODE_PRIVATE);
    }

    static String name(JSONObject release) {
        return "TingDu-Android-" + release.optString("version") + ".apk";
    }

    // The file name is local to a fresh, private system session. No reusable VIEW URI.
    static void copy(File source, OutputStream dest, String expected) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new BufferedInputStream(new FileInputStream(source))) {
            byte[] buffer = new byte[128 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) {
                dest.write(buffer, 0, n);
                hash.update(buffer, 0, n);
            }
        }
        dest.flush();
        if (!expected.equals(Sync.hex(hash.digest()))) throw new IOException("APK changed");
    }

    static void discard(Context ctx) {
        SharedPreferences prefs = journal(ctx);
        int id = prefs.getInt(SESSION, -1);
        if (id < 0) return;
        prefs.edit().remove(SESSION).apply();
        try {
            ctx.getPackageManager().getPackageInstaller().abandonSession(id);
        } catch (RuntimeException ignored) {
            // The installer may already have finished this session.
        }
    }

    static void submit(Context ctx, File apk, JSONObject release, String sha) throws Exception {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        params.setInstallReason(PackageManager.INSTALL_REASON_USER);
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        discard(ctx);
        final int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            SharedPreferences prefs = journal(ctx);
            if (!prefs.edit().putInt(SESSION, id).putString(NOTE, "上次安装没有完成。").commit())
                throw new IOException("Cannot persist update session");
            try (OutputStream out = session.openWrite(name(release), 0, apk.length())) {
                copy(apk, out, sha);
                session.fsync(out);
            }
            // Android fills in the status and confirmation Intent. Target only our private receiver.
            Intent callback = new Intent(ctx, InstallResult.class).setAction(ACTION + id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent listener = PendingIntent.getBroadcast(ctx, id, callback, flags);
            session.commit(listener.getIntentSender());
            committed = true;
        } finally {
            if (!committed) {
                try { installer.abandonSession(id); } catch (RuntimeException ignored) {}
                if (journal(ctx).getInt(SESSION, -1) == id)
                    journal(ctx).edit().remove(SESSION).apply();
            }
        }
    }

    static String failure(int status) {
        switch (status) {
        case PackageInstaller.STATUS_FAILURE_ABORTED: return "安装已取消或中断。";
        case PackageInstaller.STATUS_FAILURE_BLOCKED: return "系统未允许这次安装，请检查安装授权或设备限制。";
        case PackageInstaller.STATUS_FAILURE_INVALID: return "系统未能解析安装包，请重新检查更新。";
        case PackageInstaller.STATUS_FAILURE_CONFLICT: return "系统报告应用或签名冲突。请保留旧应用和学习资料。";
        case PackageInstaller.STATUS_FAILURE_STORAGE: return "系统存储空间不足，请腾出空间后重试。";
        case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE: return "系统报告这个安装包与设备不兼容。";
        default: return "系统未完成安装（状态 " + status + "）。";
        }
    }

    @Override public void onReceive(Context ctx, Intent event) {
        SharedPreferences prefs = journal(ctx);
        int id = prefs.getInt(SESSION, -1);
        if (id < 0 || !(ACTION + id).equals(event.getAction())
                || event.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, id) != id
                || !event.hasExtra(PackageInstaller.EXTRA_STATUS)) return;
        int status = event.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Core core = MainActivity.app;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (core != null) {
                Intent confirm = event.getParcelableExtra(Intent.EXTRA_INTENT);
                core.updates.confirm(id, confirm);
            }
            return;
        }
        if (status != PackageInstaller.STATUS_SUCCESS)
            prefs.edit().putString(NOTE, failure(status)).apply();
        if (core != null) core.updates.result(id, status);
        if (prefs.getInt(SESSION, -1) == id) prefs.edit().remove(SESSION).apply();
    }
}
