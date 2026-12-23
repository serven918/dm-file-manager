package com.dm.filemanager

import android.app.job.*
import android.content.ComponentName
import android.content.Context
import android.os.Environment
import com.dm.filemanager.core.*
import java.io.File

/** 不打开软件时，系统大约每 12 小时叫它整理一次下载文件夹 */
class TidyJob : JobService() {
    @Volatile private var stop = false
    override fun onStartJob(p: JobParameters): Boolean {
        Thread { runCatching { Tidy.run(File(Environment.getExternalStorageDirectory(), "Download"), File(filesDir, "tidy.json"), 86400_000L, true, Progress({ stop })) }.onFailure { if (it !is Cancelled) Log.add("自动整理", it) }; jobFinished(p, false) }.start(); return true }
    override fun onStopJob(p: JobParameters): Boolean { stop = true; return true }
    companion object { fun plan(c: Context, on: Boolean) { val s = c.getSystemService(JobScheduler::class.java) ?: return
        if (on) s.schedule(JobInfo.Builder(71, ComponentName(c, TidyJob::class.java)).setPeriodic(12 * 3600_000L).setRequiresBatteryNotLow(true).build()) else s.cancel(71) } }
}
