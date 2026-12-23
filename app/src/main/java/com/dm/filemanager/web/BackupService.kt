package com.dm.filemanager.web

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import com.dm.filemanager.MainActivity
import com.dm.filemanager.core.Backup
import kotlin.concurrent.thread

/** 点“现在备份”时用：切到别的应用也继续 */
class BackupService : Service() {
    private var lock: PowerManager.WakeLock? = null; private var wifi: android.net.wifi.WifiManager.WifiLock? = null; private var on = false
    override fun onBind(i: Intent?) = null
    private fun note(s: String, part: Int): Notification { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("backup", "照片备份", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "backup").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("正在备份照片").setContentText(s).setOnlyAlertOnce(true).setOngoing(true).setProgress(100, part, false)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, "停止", PendingIntent.getService(this, 1, Intent(this, BackupService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build()).build() }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (Build.VERSION.SDK_INT >= 29) startForeground(40, note("", 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(40, note("", 0))
        if (i?.action == "stop") { Backup.stopByHand(this); if (!on) stopSelf(); return START_NOT_STICKY }
        if (on) return START_NOT_STICKY; on = true; val quiet = i?.getBooleanExtra("quiet", false) == true
        lock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dm:backup").apply { acquire(6 * 3600_000L) }
        // 黑屏时 Wi-Fi 也不降速、不断开
        wifi = runCatching { @Suppress("DEPRECATION") (applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "dm:backup").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val ui = Handler(Looper.getMainLooper()); val tick = object : Runnable { override fun run() { if (!on) return; getSystemService(NotificationManager::class.java).notify(40, note(Backup.text.substringBefore('\n'), (Backup.part * 100).toInt())); ui.postDelayed(this, 1000) } }; ui.postDelayed(tick, 1000)
        thread(name = "备份") { try { Quick.ready(this); val main = Environment.getExternalStorageDirectory(); if (com.dm.filemanager.core.Roots.list.isEmpty()) com.dm.filemanager.core.Roots.list = listOf(main); Backup.run(this, main, quiet) } finally { ui.post { on = false; stopSelf() } } }
        return START_NOT_STICKY }
    override fun onDestroy() { on = false; lock?.let { if (it.isHeld) it.release() }; runCatching { wifi?.release() }; super.onDestroy() }
    companion object { fun start(c: Context, quiet: Boolean = false) { c.startForegroundService(Intent(c, BackupService::class.java).putExtra("quiet", quiet)) } }
}
