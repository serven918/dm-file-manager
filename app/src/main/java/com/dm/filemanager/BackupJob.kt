package com.dm.filemanager

import android.app.job.*
import android.content.ComponentName
import android.content.Context
import android.os.Environment
import com.dm.filemanager.core.Backup
import com.dm.filemanager.core.Roots
import com.dm.filemanager.web.Quick

/** 不打开软件时，系统在连着 Wi-Fi、电量够的时候大约每 6 小时叫它备份一次。每次最多跑几分钟，没备份完下次接着。 */
class BackupJob : JobService() {
    @Volatile private var stop = false
    override fun onStartJob(p: JobParameters): Boolean { stop = false
        Thread { runCatching { val main = Environment.getExternalStorageDirectory(); if (Roots.list.isEmpty()) Roots.list = listOf(main); Quick.ready(this); Backup.run(this, main, true, cancel = { stop }) }.onFailure { com.dm.filemanager.core.Log.add("自动备份", it) }; if (!stop) jobFinished(p, false) }.start(); return true }
    override fun onStopJob(p: JobParameters): Boolean { stop = true; return false }
    companion object { fun plan(c: Context, on: Boolean) { val s = c.getSystemService(JobScheduler::class.java) ?: return
        if (on) s.schedule(JobInfo.Builder(72, ComponentName(c, BackupJob::class.java)).setPeriodic(6 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setRequiresBatteryNotLow(true).build()) else s.cancel(72) } }
}
