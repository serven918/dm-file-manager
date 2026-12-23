package com.dm.filemanager.web

import com.dm.filemanager.core.*
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/** 手机上的小网站：电脑浏览器登录后可以管理文件。只绑定在 Wi-Fi 地址上。 */
class WebServer(host: String?, port: Int, private val pin: String, private val html: String, private val onChange: () -> Unit = {}) : NanoHTTPD(host, port) {
    private val sessions = java.util.Collections.synchronizedSet(HashSet<String>())
    private var fails = 0
    private var lockedUntil = 0L
    private class Http(val code: Response.Status, msg: String) : IOException(msg)

    override fun serve(s: IHTTPSession): Response {
        val r = try { route(s) } catch (e: Http) { json(e.code, JSONObject().put("error", e.message)) }
        catch (e: Exception) { json(Response.Status.INTERNAL_ERROR, JSONObject().put("error", e.message ?: "出错了")) }
        // 出错时上传内容可能没读完，关闭连接避免错位
        if (r.status.requestStatus >= 400) r.closeConnection(true)
        r.addHeader("X-Content-Type-Options", "nosniff"); r.addHeader("X-Frame-Options", "DENY")
        r.addHeader("Referrer-Policy", "no-referrer"); r.addHeader("Cache-Control", "no-store")
        return r
    }
    private fun json(c: Response.Status, o: JSONObject) = newFixedLengthResponse(c, "application/json; charset=utf-8", o.toString())
    private fun ok(o: JSONObject = JSONObject().put("ok", true)) = json(Response.Status.OK, o)
    private fun len(s: IHTTPSession) = s.headers["content-length"]?.toLongOrNull() ?: 0L
    private fun body(s: IHTTPSession): JSONObject {
        val n = len(s); if (n > 1_000_000) throw Http(Response.Status.BAD_REQUEST, "请求太大")
        val b = ByteArray(n.toInt()); java.io.DataInputStream(s.inputStream).readFully(b)
        return JSONObject(String(b, Charsets.UTF_8))
    }
    /** 只允许访问手机存储里的文件，回收站目录除外 */
    private fun safe(path: String?): File {
        val f = File(path ?: throw Http(Response.Status.BAD_REQUEST, "缺少路径")).canonicalFile
        val root = Roots.list.map { it.canonicalFile }.filter { Roots.inside(f, it) }.maxByOrNull { it.path.length } ?: throw Http(Response.Status.FORBIDDEN, "不允许访问")
        if (Roots.inside(f, File(root, Trash.DIR)) || Roots.inside(f, File(root, Vault.DIR))) throw Http(Response.Status.FORBIDDEN, "不允许访问")
        return f
    }
    private fun paths(o: JSONObject) = o.getJSONArray("paths").let { a -> List(a.length()) { safe(a.getString(it)) } }

    private fun route(s: IHTTPSession): Response {
        val u = s.uri; val post = s.method == Method.POST
        if (u == "/") return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html).apply {
            addHeader("Content-Security-Policy", "default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; frame-ancestors 'none'") }
        // 自定义请求头：别的网站无法冒充发出修改请求
        if (post && s.headers["x-dm"] != "1") throw Http(Response.Status.FORBIDDEN, "请求无效")
        if (u == "/api/login" && post) return login(body(s))
        val sid = s.headers["cookie"]?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("dm=") }?.substring(3)
        if (sid == null || sid !in sessions) throw Http(Response.Status.UNAUTHORIZED, "请先登录")
        val q = s.parameters
        if (post) {
            val r = when (u) {
                "/api/delete" -> { val l = paths(body(s)); var n = 0; val err = ArrayList<String>()
                    l.forEach { try { Trash.put(it); n++ } catch (e: Exception) { err += e.message ?: it.name } }
                    ok(JSONObject().put("done", n).put("errors", JSONArray(err))) }
                "/api/rename" -> { val o = body(s); val f = safe(o.getString("path"))
                    if (Roots.list.any { it.canonicalPath == f.path }) throw Http(Response.Status.FORBIDDEN, "不能重命名整个存储")
                    FileOps.rename(f, o.getString("name")); ok() }
                "/api/mkdir" -> { val o = body(s); FileOps.create(safe(o.getString("dir")), o.getString("name"), true); ok() }
                "/api/restore" -> { val id = body(s).getString("id"); Trash.restore(Trash.list().firstOrNull { it.id == id } ?: throw Http(Response.Status.NOT_FOUND, "找不到")); ok() }
                "/api/upload" -> upload(s, safe(q["dir"]?.firstOrNull()), q["name"]?.firstOrNull() ?: "")
                else -> throw Http(Response.Status.NOT_FOUND, "找不到")
            }
            onChange(); return r
        }
        return when (u) {
            "/api/roots" -> ok(JSONObject().put("roots", JSONArray(Roots.list.mapIndexed { i, r ->
                JSONObject().put("name", if (i == 0) "内部存储" else r.name).put("path", r.canonicalPath).put("free", r.freeSpace).put("total", r.totalSpace) })))
            "/api/list" -> { val d = safe(q["path"]?.firstOrNull())
                ok(JSONObject().put("path", d.path).put("files", JSONArray(FileOps.list(d, SortBy.NAME, false, q["hidden"]?.firstOrNull() == "1").map {
                    JSONObject().put("name", it.name).put("path", it.path).put("dir", it.isDirectory).put("size", if (it.isDirectory) 0 else it.length()).put("time", it.lastModified()) }))) }
            "/api/trash" -> ok(JSONObject().put("items", JSONArray(Trash.list().map { JSONObject().put("id", it.id).put("name", it.origin.name).put("from", it.origin.parent).put("time", it.time) })))
            "/file" -> file(safe(q["path"]?.firstOrNull()))
            "/zip" -> zip(q["path"].orEmpty().map { safe(it) })
            else -> throw Http(Response.Status.NOT_FOUND, "找不到")
        }
    }
    @Synchronized private fun login(o: JSONObject): Response {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) throw Http(Response.Status.FORBIDDEN, "输错次数太多，请 ${(lockedUntil - now) / 1000 + 1} 秒后再试")
        if (!MessageDigest.isEqual(o.optString("pin").toByteArray(), pin.toByteArray())) {
            if (++fails >= 5) { fails = 0; lockedUntil = now + 60_000 }
            throw Http(Response.Status.UNAUTHORIZED, "密码不对")
        }
        fails = 0
        val t = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        sessions += t
        return ok().apply { addHeader("Set-Cookie", "dm=$t; HttpOnly; SameSite=Strict; Path=/") }
    }
    private fun upload(s: IHTTPSession, dir: File, name: String): Response {
        FileOps.nameError(name)?.let { throw Http(Response.Status.BAD_REQUEST, it) }
        if (!dir.isDirectory) throw Http(Response.Status.BAD_REQUEST, "文件夹不存在")
        var left = s.headers["content-length"]?.toLongOrNull() ?: throw Http(Response.Status.BAD_REQUEST, "缺少大小")
        if (left > dir.usableSpace) throw Http(Response.Status.BAD_REQUEST, "手机空间不够")
        val tmp = FileOps.unique(dir, ".dm-up-${System.nanoTime()}")
        try {
            tmp.outputStream().use { o -> val b = ByteArray(256 * 1024)
                while (left > 0) { val n = s.inputStream.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (n < 0) throw IOException("上传中断"); o.write(b, 0, n); left -= n } }
            val t = synchronized(this) { FileOps.unique(dir, name).also { if (!tmp.renameTo(it)) throw IOException("保存失败") } }
            return ok(JSONObject().put("name", t.name))
        } finally { tmp.delete() }
    }
    private fun disp(n: String) = "attachment; filename*=UTF-8''" + URLEncoder.encode(n, "UTF-8").replace("+", "%20")
    private fun file(f: File): Response {
        if (!f.isFile) throw Http(Response.Status.NOT_FOUND, "文件不存在")
        // 一律作为下载，不在浏览器里直接打开，避免手机里的网页文件冒用登录身份
        return newFixedLengthResponse(Response.Status.OK, "application/octet-stream", f.inputStream(), f.length()).apply { addHeader("Content-Disposition", disp(f.name)) }
    }
    private fun zip(files: List<File>): Response {
        if (files.isEmpty()) throw Http(Response.Status.BAD_REQUEST, "没有选择文件")
        val out = java.io.PipedOutputStream(); val inp: InputStream = java.io.PipedInputStream(out, 256 * 1024)
        Thread {
            runCatching {
                java.util.zip.ZipOutputStream(out).use { z ->
                    z.setLevel(1)
                    fun add(f: File, n: String) {
                        if (Trash.own(f.name)) return
                        z.putNextEntry(java.util.zip.ZipEntry(if (f.isDirectory) "$n/" else n))
                        if (f.isFile) f.inputStream().use { it.copyTo(z) }
                        z.closeEntry()
                        if (f.isDirectory) f.listFiles()?.forEach { add(it, "$n/${it.name}") }
                    }
                    files.forEach { add(it, it.name) }
                }
            }
        }.apply { isDaemon = true }.start()
        return newChunkedResponse(Response.Status.OK, "application/zip", inp).apply { addHeader("Content-Disposition", disp(if (files.size == 1) files[0].name + ".zip" else "DM下载.zip")) }
    }
}
