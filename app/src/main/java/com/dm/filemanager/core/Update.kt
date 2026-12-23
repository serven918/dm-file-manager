package com.dm.filemanager.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

/** 检查更新、我的软件：都从 GitHub 读公开信息，不带任何个人信息 */
object Update {
    const val REPO = "serven918/dm-file-manager"
    const val DM_REPO = "serven918/dm-release"
    const val PREFIX = "DM-files-"
    fun page(repo: String, dir: String = "release") = "https://github.com/$repo/tree/main/$dir"
    /** 收哪个分支的更新 */
    @Volatile var beta = false
    private const val GATE = "cab9504a4cfac1db3166c7434d0d46d2c9681069882b3346a60dabc08cde23a9"
    fun gate(pin: String) = java.security.MessageDigest.getInstance("SHA-256").digest("dm-files:$pin".toByteArray()).joinToString("") { "%02x".format(it) } == GATE
    class Note(val version: String, val date: String, val items: List<String>)
    class Info(val latest: String, val newer: Boolean, val url: String, val notes: List<Note>)

    private fun get(u: String, accept: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000; c.setRequestProperty("Accept", accept); c.setRequestProperty("Cache-Control", "no-cache")
        try { if (c.responseCode != 200) throw IOException("网络错误 ${c.responseCode}"); return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }
    /** 先走 API（没有缓存），次数用完再走 raw */
    private fun file(path: String, branch: String) = try { get("https://api.github.com/repos/$REPO/contents/$path?ref=$branch", "application/vnd.github.raw") } catch (e: IOException) { get("https://raw.githubusercontent.com/$REPO/$branch/$path", "*/*") }
    /** 收测试版的人两边都看，哪边新用哪边 */
    fun check(now: String): Info {
        fun ver(b: String) = JSONObject(file("version.json", b)).getString("version")
        var b = "main"; var v = ver(b)
        if (beta) runCatching { ver("beta") }.getOrNull()?.let { if (cmp(it, v) > 0) { v = it; b = "beta" } }
        val newer = cmp(v, now) > 0
        return Info(v, newer, "https://github.com/$REPO/raw/$b/release/$PREFIX$v${if (b == "beta") "-bate" else ""}.apk", if (newer) runCatching { notes(file("CHANGELOG.md", b)).filter { cmp(it.version, now) > 0 } }.getOrDefault(emptyList()) else emptyList())
    }
    /** 下载到旁边的临时文件，完整了才改名 */
    fun fetch(url: String, to: File, cancelled: () -> Boolean = { false }, onPart: (Float) -> Unit): File {
        val part = File(to.path + ".part"); to.parentFile!!.mkdirs()
        val c = URL(url).openConnection() as HttpURLConnection; c.connectTimeout = 15000; c.readTimeout = 30000; c.setRequestProperty("Accept-Encoding", "identity")
        try { if (c.responseCode != 200) throw IOException("网络错误 ${c.responseCode}"); val all = c.contentLengthLong; var n = 0L
            c.inputStream.use { i -> part.outputStream().use { o -> val b = ByteArray(128 * 1024); while (true) { if (cancelled()) throw Cancelled(); val r = i.read(b); if (r < 0) break; o.write(b, 0, r); n += r; if (all > 0) onPart(n.toFloat() / all) } } }
            if (n == 0L || (all > 0 && n != all)) throw IOException("没有下载完整"); to.delete(); if (!part.renameTo(to)) throw IOException("保存失败"); return to
        } finally { c.disconnect(); part.delete() }
    }
    /** 在 release 文件夹里找某个软件最新的安装包 */
    fun latest(repo: String, prefix: String, ext: String, dir: String = "release"): String? = pick(get("https://api.github.com/repos/$repo/contents/$dir?ref=main", "application/vnd.github+json"), prefix, ext)?.let { "https://github.com/$repo/raw/main/$dir/$it" }
    fun pick(json: String, prefix: String, ext: String): String? {
        val re = Regex("^" + Regex.escape(prefix) + "(\\d+(?:\\.\\d+){1,2})\\." + ext + "$"); val a = JSONArray(json)
        return List(a.length()) { a.getJSONObject(it).getString("name") }.mapNotNull { n -> re.find(n)?.let { it.groupValues[1] to n } }.maxWithOrNull { x, y -> cmp(x.first, y.first) }?.second
    }
    fun cmp(a: String, b: String): Int { val x = a.split('.').map { it.toIntOrNull() ?: 0 }; val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0..2) { val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d }; return 0 }
    fun notes(t: String) = t.split(Regex("(?m)^## ")).drop(1).mapNotNull { b -> val l = b.lines(); Regex("^(\\d+\\.\\d+\\.\\d+)[（(](.*)[）)]").find(l[0])?.let { m -> Note(m.groupValues[1], m.groupValues[2], l.filter { it.startsWith("- ") }.map { it.drop(2) }) } }
}

/** 只存在手机里的运行记录；用户自己点“导出”才会发出去 */
object Log {
    private var f: File? = null
    fun start(dir: File) {
        f = File(dir, "dm-log.txt")
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> add("软件闪退", e); old?.uncaughtException(t, e) }
    }
    @Synchronized fun add(what: String, e: Throwable) { runCatching {
        val x = f ?: return; if (x.length() > 300_000) x.writeText(x.readText().takeLast(100_000))
        x.appendText(SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(Date()) + " $what\n" + e.stackTraceToString().take(3000) + "\n") } }
    fun text() = f?.takeIf { it.exists() }?.readText().orEmpty()
}
