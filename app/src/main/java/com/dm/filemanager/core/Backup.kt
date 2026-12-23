package com.dm.filemanager.core

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.*
import com.dm.core.QuickTransfer
import com.dm.filemanager.web.Quick
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** 照片备份：U 盘、存储卡直接复制；电脑用快传（要先配对）。只复制，从不删手机里的照片。 */
object Backup {
    /** id：电脑是配对编号，U 盘是它的路径 */
    class Target(val kind: String, val id: String, val name: String)
    class Result(val done: Int, val left: Int, val error: String?)
    var running by mutableStateOf(false); private set
    var text by mutableStateOf(""); private set
    var part by mutableFloatStateOf(0f); private set
    var last by mutableStateOf<String?>(null); private set
    /** 每次有变化加一 */
    var version by mutableIntStateOf(0); private set
    private val busy = java.util.concurrent.atomic.AtomicBoolean(); @Volatile private var stopped = false
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    private fun sp(c: Context) = c.getSharedPreferences("backup", Context.MODE_PRIVATE)
    fun target(c: Context) = sp(c).let { s -> s.getString("kind", null)?.let { Target(it, s.getString("id", "")!!, s.getString("name", "")!!) } }
    fun set(c: Context, t: Target?) { sp(c).edit().apply { if (t == null) { remove("kind"); remove("id"); remove("name") } else { putString("kind", t.kind); putString("id", t.id); putString("name", t.name) } }.apply(); version++ }
    fun auto(c: Context) = sp(c).getBoolean("auto", false); fun auto(c: Context, on: Boolean) { sp(c).edit().putBoolean("auto", on).apply(); version++ }
    fun all(c: Context) = sp(c).getBoolean("all", false); fun all(c: Context, on: Boolean) { sp(c).edit().putBoolean("all", on).apply(); version++ }
    fun lastTime(c: Context) = sp(c).getLong("time", 0)

    /** 要备份的照片视频；all=false 时只要相机拍的 */
    fun source(root: File, all: Boolean, p: Progress): List<File> { val out = ArrayList<File>()
        (if (all) listOf(root) else listOf(File(root, "DCIM"))).filter { it.isDirectory }.forEach { r -> Search.walk(r, p, false) { f -> if (Kind.of(f.name).let { it == Kind.IMAGE || it == Kind.VIDEO } && !Roots.inside(f, File(root, "Android")) && f.length() > 0) out += f } }
        return out.sortedBy { it.lastModified() } }
    private fun key(f: File) = "${f.length()}|${f.lastModified()}|${f.path}"
    private fun log(c: Context, t: Target) = File(c.filesDir, "backup-" + Integer.toHexString((t.kind + t.id).hashCode()) + ".txt")
    private fun read(l: File) = if (l.isFile) l.readLines().toHashSet() else HashSet()
    /** U 盘上的位置：按类型和月份分文件夹 */
    fun place(base: File, f: File) = File(base, (if (Kind.of(f.name) == Kind.VIDEO) "视频" else "照片") + "/" + java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(f.lastModified())))
    private fun same(a: File, b: File, p: Progress): Boolean { if (a.length() != b.length()) return false
        a.inputStream().buffered(1 shl 18).use { x -> b.inputStream().buffered(1 shl 18).use { y -> val m = ByteArray(1 shl 16); val n = ByteArray(1 shl 16)
            while (true) { p.check(); val k = x.read(m); if (k < 0) return true; var g = 0; while (g < k) { val r = y.read(n, g, k - g); if (r < 0) return false; g += r }; for (i in 0 until k) if (m[i] != n[i]) return false } } } }
    /** 复制一张；盘里已经有一样的就跳过，名字相同内容不同的另存，不覆盖 */
    fun copyOne(f: File, base: File, p: Progress): File { val d = place(base, f); if (!d.isDirectory && !d.mkdirs()) throw IOException("U 盘不能写入")
        val t = File(d, f.name); if (t.isFile && same(f, t, p)) return t
        if (d.usableSpace < f.length() + (1 shl 20)) throw IOException("U 盘空间不够")
        val tmp = FileOps.unique(d, ".dm-tmp-${System.nanoTime()}"); try { FileOps.copyTree(f, tmp, p); val to = if (t.exists()) FileOps.unique(d, f.name) else t; if (!tmp.renameTo(to)) throw IOException("保存失败：${f.name}"); return to } catch (e: Exception) { tmp.delete(); throw e } }
    private fun wifi(c: Context) = c.getSystemService(ConnectivityManager::class.java)?.let { it.activeNetwork != null && !it.isActiveNetworkMetered } == true
    private fun usb(t: Target) = File(t.id).takeIf { it.isDirectory && it.canWrite() }
    /** 还有多少没备份 */
    fun pending(c: Context, root: File, p: Progress): List<File> { val t = target(c) ?: return emptyList(); val done = read(log(c, t)); return source(root, all(c), p).filter { key(it) !in done } }

    /** 在后台线程调用；quiet：自动备份时找不到目标不算错 */
    fun run(c: Context, root: File, quiet: Boolean, name: String = android.os.Build.MODEL ?: "手机", cancel: () -> Boolean = { false }): Result? {
        val t = target(c) ?: return null; if (!busy.compareAndSet(false, true)) return null; stopped = false; var ok = 0; var all = 0; var err: String? = null; var here = true
        val p = Progress({ stopped || cancel() })
        fun say(s: String, f: Float) = ui.post { text = s; part = f }
        ui.post { running = true; text = "正在查找…"; part = 0f }
        try { val log = log(c, t); val todo = pending(c, root, p); all = todo.size; if (todo.isEmpty()) return Result(0, 0, null)
            java.io.FileWriter(log, true).use { w -> fun mark(f: File) { w.write(key(f) + "\n"); w.flush(); ok++ }
                if (t.kind == "usb") { val d = usb(t); if (d == null) { here = false; throw IOException("没找到“${t.name}”，请插好再试") }; val base = File(d, "DM备份/" + name.replace(Regex("[/\\\\:*?\"<>|]"), "_"))
                    todo.forEachIndexed { i, f -> p.check(); say("${i + 1} / ${todo.size}\n${f.name}", i / todo.size.toFloat()); if (f.isFile) { copyOne(f, base, p); mark(f) } } }
                else { if (!wifi(c)) { here = false; throw IOException("请先连上 Wi-Fi") }; val (h, port) = Quick.locate(t.id) ?: run { here = false; throw IOException("没找到“${t.name}”，请在电脑上打开 DM 软件，并连同一个 Wi-Fi") }
                    todo.chunked(40).forEach { l -> p.check(); val g = l.filter { it.isFile }; val base = ok; if (g.isEmpty()) return@forEach
                        val r = Quick.push(h, port, g, { stopped || cancel() }, { i -> mark(g[i]) }) { i, n -> say("${base + i + 1} / ${todo.size}\n$n", (base + i) / todo.size.toFloat()) }
                        if (r.needPair) throw IOException("和“${t.name}”的配对没有了，请重新选一次"); if (r.stopped) throw Cancelled(); if (!r.ok) throw IOException("“${t.name}”没有接收") } } } }
        catch (e: Cancelled) { err = "已停止" } catch (e: Exception) { err = e.message ?: "备份失败"; if (here) Log.add("备份", e) }
        finally { busy.set(false); val left = all - ok; if (ok > 0) sp(c).edit().putLong("time", System.currentTimeMillis()).apply()
            ui.post { running = false; version++; if (!(quiet && !here)) last = if (err == null) (if (ok == 0) "都备份好了，没有新照片" else "备份完成，新增 $ok 个") else "$err" + if (ok > 0) "。这次备份了 $ok 个，还剩 $left 个" else "" } }
        return Result(ok, all - ok, err) }
    fun stop() { stopped = true }
    /** 用户自己点了停止：6 小时内不再自动开始，免得刚停又来 */
    fun stopByHand(c: Context) { stop(); sp(c).edit().putLong("hold", System.currentTimeMillis() + 6 * 3600_000L).apply() }
    fun held(c: Context) = sp(c).getLong("hold", 0) > System.currentTimeMillis()
    fun unhold(c: Context) { sp(c).edit().remove("hold").apply() }
    /** U 盘插着，或者电脑在同一个 Wi-Fi 里开着 DM 软件 */
    fun reachable(c: Context): Boolean { val t = target(c) ?: return false; return if (t.kind == "usb") usb(t) != null else wifi(c) && Quick.locate(t.id) != null }
}
/** 设置备份成一个文件，换手机或重装后导入 */
object Settings {
    private val KEYS = listOf("grid", "hidden", "dual", "sort", "desc", "style", "marks", "autoUp", "tidyAuto")
    fun out(c: Context): String { val s = c.getSharedPreferences("dm", Context.MODE_PRIVATE).all; val b = c.getSharedPreferences("backup", Context.MODE_PRIVATE)
        return JSONObject().put("app", "DM-files").put("v", 1).put("set", JSONObject().apply { KEYS.forEach { k -> s[k]?.let { put(k, it) } } }).put("backupAll", b.getBoolean("all", false)).toString(1) }
    /** 只认得出的设置才写入，类型不对的跳过 */
    fun load(c: Context, text: String): Int { val j = runCatching { JSONObject(text) }.getOrNull(); if (j?.optString("app") != "DM-files") throw IOException("这不是 DM文件管理器 的设置文件"); val s = j.getJSONObject("set"); var n = 0
        c.getSharedPreferences("dm", Context.MODE_PRIVATE).edit().apply { KEYS.forEach { k -> when (val v = s.opt(k)) { is Boolean -> if (k !in setOf("sort", "style", "marks")) { putBoolean(k, v); n++ }
            is Int -> if (k == "sort" && v in SortBy.entries.indices) { putInt(k, v); n++ }
            is String -> if (k == "style" && v in setOf("auto", "default", "dark", "green")) { putString(k, v); n++ } else if (k == "marks" && runCatching { JSONArray(v) }.isSuccess) { putString(k, v); n++ } } } }.commit()
        c.getSharedPreferences("backup", Context.MODE_PRIVATE).edit().putBoolean("all", j.optBoolean("backupAll")).apply(); return n }
}
