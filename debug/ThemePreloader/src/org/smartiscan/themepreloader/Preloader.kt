package org.smartiscan.themepreloader

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.security.MessageDigest

private const val TAG = "SmtThemePreloader"
private const val PACK_DIR = "/system_ext/etc/smartiscan/theme-packs"
private const val PREFS = "preloaded"
private const val EXTRA_KEY = "org.smartiscan.themepreloader.KEY"
private const val MAX_PACK_BYTES = 200L * 1024 * 1024 // THEME-SPEC 4: pack <= 200MB

/**
 * Installs every pack in [PACK_DIR] once. A pack is identified by file name + sha256, so a pack
 * the user uninstalled is not installed again, while a rebuilt pack (new hash) is.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        Thread {
            try {
                preload(context.applicationContext)
            } catch (e: Exception) {
                Log.e(TAG, "preload failed", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun preload(context: Context) {
        val files = File(PACK_DIR).listFiles { f -> f.isFile && f.name.endsWith(".smtapk") }
            ?.sortedBy { it.name } ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val installer = context.packageManager.packageInstaller
        for (f in files) {
            if (f.length() > MAX_PACK_BYTES) {
                Log.w(TAG, "${f.name}: larger than $MAX_PACK_BYTES bytes, skipped")
                continue
            }
            val key = "${f.name}:${sha256(f)}"
            if (prefs.getBoolean(key, false)) continue
            Log.i(TAG, "installing ${f.name}")
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val id = installer.createSession(params)
            installer.openSession(id).use { s ->
                f.inputStream().use { input ->
                    s.openWrite("base.apk", 0, f.length()).use { out ->
                        input.copyTo(out)
                        s.fsync(out)
                    }
                }
                val result = Intent(context, InstallResultReceiver::class.java).putExtra(EXTRA_KEY, key)
                val pi = PendingIntent.getBroadcast(
                    context, id, result,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                s.commit(pi.intentSender)
            }
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Log.i(TAG, "installed $pkg ($key)")
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, true).apply()
        } else {
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            Log.w(TAG, "install of $key failed: $status $msg")
        }
    }
}
