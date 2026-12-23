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
    private var lock: PowerManager.WakeLock? = null; private var on = false
    override fun onBind(i: Intent?) = null
    private fun note(s: String, part: Int): Notification { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("backup", "照片备份", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "backup").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("正在备份照片").setContentText(s).setOnlyAlertOnce(true).setOngoing(true).setProgress(100, part, false)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build() }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (Build.VERSION.SDK_INT >= 29) startForeground(40, note("", 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(40, note("", 0))
        if (on) return START_NOT_STICKY; on = true
        lock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dm:backup").apply { acquire(6 * 3600_000L) }
        val ui = Handler(Looper.getMainLooper()); val tick = object : Runnable { override fun run() { if (!on) return; getSystemService(NotificationManager::class.java).notify(40, note(Backup.text.substringBefore('\n'), (Backup.part * 100).toInt())); ui.postDelayed(this, 1000) } }; ui.postDelayed(tick, 1000)
        thread(name = "备份") { try { Quick.ready(this); Backup.run(this, Environment.getExternalStorageDirectory(), false) } finally { ui.post { on = false; stopSelf() } } }
        return START_NOT_STICKY }
    override fun onDestroy() { on = false; lock?.let { if (it.isHeld) it.release() }; super.onDestroy() }
    companion object { fun start(c: Context) { c.startForegroundService(Intent(c, BackupService::class.java)) } }
}
