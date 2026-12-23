package com.dm.filemanager

import android.app.job.*
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.PowerManager
import android.provider.MediaStore
import com.dm.filemanager.core.Backup
import com.dm.filemanager.core.Log
import com.dm.filemanager.core.Progress
import com.dm.filemanager.core.Roots
import com.dm.filemanager.web.BackupService
import com.dm.filemanager.web.Quick

/**
 * 自动备份：不用打开软件，黑屏、切到别的应用也会跑。
 * 三个时机：拍了新照片；大约每小时看一次（连上 Wi-Fi、电脑刚打开的情况）；插上 U 盘。
 */
object AutoBackup {
    private const val HOURLY = 72; private const val PHOTO = 73; private const val NOW = 74
    private fun wants(c: Context) = Backup.auto(c) && Backup.target(c) != null
    /** 系统允不允许软件在后台长时间运行 */
    fun free(c: Context) = c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true
    private fun build(c: Context, id: Int) = JobInfo.Builder(id, ComponentName(c, BackupJob::class.java)).apply { if (Backup.target(c)?.kind == "pc") setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED) }
    /** 按现在的设置安排好；关掉自动备份就全部取消 */
    fun plan(c: Context) { val s = c.getSystemService(JobScheduler::class.java) ?: return
        if (!wants(c)) { listOf(HOURLY, PHOTO, NOW).forEach(s::cancel); return }
        runCatching { s.schedule(build(c, HOURLY).setPeriodic(3600_000L).setPersisted(true).build()); watch(c) }.onFailure { Log.add("安排自动备份", it) } }
    /** 相册有新照片、视频时叫醒；等一分钟，连拍时一起备份。这种任务用一次就没了，每次都要重新安排 */
    fun watch(c: Context) { if (!wants(c)) return; runCatching { val b = build(c, PHOTO).setTriggerContentUpdateDelay(60_000L).setTriggerContentMaxDelay(5 * 60_000L)
        listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).forEach { b.addTriggerContentUri(JobInfo.TriggerContentUri(it, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS)) }
        c.getSystemService(JobScheduler::class.java)?.schedule(b.build()) }.onFailure { Log.add("安排自动备份", it) } }
    fun soon(c: Context) { if (wants(c)) runCatching { c.getSystemService(JobScheduler::class.java)?.schedule(build(c, NOW).setMinimumLatency(3000).setOverrideDeadline(60_000L).build()) } }

    /**
     * 有新照片、目标也在，才开始；没有就安静地结束，不弹通知。在后台线程调用。
     * 能开前台服务就用它（黑屏、切窗口都不停）；系统不让开时，就在任务里直接备份，一次几分钟，没完下次接着。
     */
    fun go(c: Context, cancel: () -> Boolean = { false }): Boolean {
        if (!wants(c) || Backup.running || Backup.held(c)) return false
        val main = MainVM.testRoots?.first()?.second ?: Environment.getExternalStorageDirectory(); if (Roots.list.isEmpty()) Roots.list = listOf(main); Quick.ready(c)
        if (Backup.pending(c, main, Progress(cancel)).isEmpty() || !Backup.reachable(c)) return false
        if (runCatching { BackupService.start(c, true) }.isSuccess) return true
        Backup.run(c, main, true, cancel = cancel); return true }
}
class BackupJob : JobService() {
    @Volatile private var stop = false
    override fun onStartJob(p: JobParameters): Boolean { stop = false
        Thread { runCatching { AutoBackup.go(this) { stop } }.onFailure { if (it !is com.dm.filemanager.core.Cancelled) Log.add("自动备份", it) }; AutoBackup.watch(this); jobFinished(p, false) }.start(); return true }
    override fun onStopJob(p: JobParameters): Boolean { stop = true; AutoBackup.watch(this); return false }
}
/** 插上 U 盘、存储卡 */
class UsbIn : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_MEDIA_MOUNTED && Backup.target(c)?.kind == "usb") AutoBackup.soon(c) } }
