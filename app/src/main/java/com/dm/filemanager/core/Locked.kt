package com.dm.filemanager.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.*
import com.dm.filemanager.BuildConfig
import com.dm.filemanager.ILocked
import rikka.shizuku.Shizuku
import java.io.File
import java.io.IOException

/** 只允许碰 Android/data 和 Android/obb；链接指到外面的不认 */
object LockedPath {
    fun check(root: File, path: String): File { val f = File(path).canonicalFile; val r = root.canonicalFile
        if (listOf("data", "obb").none { Roots.inside(f, File(r, it)) }) throw SecurityException("不允许访问"); return f }
    /** 只能删应用文件夹里面的东西，不能删掉整个应用的文件夹 */
    fun canDelete(root: File, f: File) = f.path.removePrefix(root.canonicalPath + "/").split('/').size >= 3
}
/** 由 Shizuku 用更高的权限运行，和软件本身不在同一个进程 */
class LockedService : ILocked.Stub() {
    private val root = File("/storage/emulated/0/Android")
    override fun destroy() { System.exit(0) }
    override fun list(path: String, from: Int): Array<String> = (LockedPath.check(root, path).listFiles() ?: throw IllegalStateException("打不开这个文件夹")).sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() })).drop(from).take(500)
        .map { "${if (it.isDirectory) "d" else "f"}|${if (it.isDirectory) 0 else it.length()}|${it.lastModified()}|${it.name}" }.toTypedArray()
    override fun open(path: String): ParcelFileDescriptor = ParcelFileDescriptor.open(LockedPath.check(root, path), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun delete(path: String): Boolean { val f = LockedPath.check(root, path); if (!LockedPath.canDelete(root, f)) throw SecurityException("不能删除整个应用文件夹"); FileOps.purge(f); return !f.exists() }
}
/** 连接 Shizuku，读系统锁住的应用文件夹 */
object Locked {
    enum class St { NONE, OFF, ASK, NO, READY, FAIL }
    class Item(val path: String, val name: String, val dir: Boolean, val size: Long, val time: Long)
    const val APP = "moe.shizuku.privileged.api"
    val ROOT = "/storage/emulated/0/Android"
    var state by mutableStateOf(St.OFF); internal set
    @Volatile internal var svc: ILocked? = null; private var bound = false
    private val args by lazy { Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, LockedService::class.java.name)).daemon(false).processNameSuffix("locked").version(BuildConfig.VERSION_CODE) }
    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) { if (b != null && b.pingBinder()) { svc = ILocked.Stub.asInterface(b); state = St.READY } else state = St.FAIL }
        override fun onServiceDisconnected(n: ComponentName?) { svc = null; bound = false; if (state == St.READY) state = St.OFF }
    }
    private val answer = Shizuku.OnRequestPermissionResultListener { _, r -> if (r == PackageManager.PERMISSION_GRANTED) bind() else state = St.NO }
    private val dead = Shizuku.OnBinderDeadListener { svc = null; bound = false; state = St.OFF }
    private var hooked = false
    fun check(c: Context) { try {
        if (!hooked) { hooked = true; Shizuku.addRequestPermissionResultListener(answer); Shizuku.addBinderDeadListener(dead) }
        if (svc?.asBinder()?.pingBinder() == true) { state = St.READY; return }
        val installed = runCatching { c.packageManager.getPackageInfo(APP, 0) }.isSuccess
        if (!Shizuku.pingBinder()) { state = if (installed) St.OFF else St.NONE; return }
        if (Shizuku.isPreV11()) { state = St.OFF; return }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bind() else state = if (Shizuku.shouldShowRequestPermissionRationale()) St.NO else St.ASK
    } catch (e: Throwable) { Log.add("连接 Shizuku", e); state = St.FAIL } }
    fun ask() { runCatching { Shizuku.requestPermission(7) }.onFailure { Log.add("Shizuku 授权", it); state = St.FAIL } }
    private fun bind() { if (bound) return; try { Shizuku.bindUserService(args, conn); bound = true } catch (e: Throwable) { bound = false; Log.add("Shizuku 服务", e); state = St.FAIL } }
    private fun need() = svc ?: throw IOException("Shizuku 已断开，请重新打开它")
    private fun <T> call(f: () -> T): T = try { f() } catch (e: android.os.DeadObjectException) { svc = null; throw IOException("Shizuku 已断开，请重新打开它") } catch (e: SecurityException) { throw IOException(e.message ?: "不允许访问") } catch (e: IllegalStateException) { throw IOException(e.message ?: "打不开这个文件夹") }
    fun list(path: String, p: Progress): List<Item> = call { val out = ArrayList<Item>(); while (true) { p.check(); val a = need().list(path, out.size); a.forEach { s -> val x = s.split('|', limit = 4); out += Item("$path/${x[3]}", x[3], x[0] == "d", x[1].toLong(), x[2].toLong()) }; if (a.size < 500) break }; out }
    /** 拷出来一份，不动原来的 */
    fun copy(i: Item, to: File, p: Progress) { if (i.dir) { if (!to.isDirectory && !to.mkdirs()) throw IOException("无法创建文件夹：${to.name}"); list(i.path, p).forEach { x -> if (x.name != "." && x.name != ".." && '/' !in x.name) copy(x, File(to, x.name), p) }; return }
        try { call { need().open(i.path) }.use { d -> java.io.FileInputStream(d.fileDescriptor).use { s -> to.outputStream().use { o -> val b = ByteArray(256 * 1024); while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); p.add(n, i.name) } } } }
            to.setLastModified(i.time) } catch (e: Exception) { to.delete(); throw e } }
    fun delete(i: Item) { if (!call { need().delete(i.path) }) throw IOException("删除失败：${i.name}") }
}
