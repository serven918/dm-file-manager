package com.dm.filemanager
import com.dm.filemanager.core.*
import com.dm.filemanager.web.WebServer
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class CoreTest {
    @get:Rule val tmp = TemporaryFolder(); lateinit var r: File; val p = Progress()
    @Before fun up() { r = tmp.newFolder("sd").canonicalFile; Roots.list = listOf(r) }
    fun f(path: String, s: String = path) = File(r, path).apply { parentFile!!.mkdirs(); writeText(s) }
    fun fails(b: () -> Unit) { try { b() } catch (e: Exception) { return }; fail("应该失败") }

    @Test fun trashAndRestore() {
        val a = f("d/a.txt"); f("d/sub/b.txt"); Trash.put(File(r, "d")); assertFalse(a.exists())
        assertEquals(0, FileOps.list(r, SortBy.NAME, false, true).size); Trash.restore(Trash.list().single()); assertEquals("d/a.txt", a.readText())
        Trash.put(a); f("d/a.txt", "new"); assertEquals("a (1).txt", Trash.restore(Trash.list().single()).name); assertEquals("new", a.readText())
        fails { Trash.put(r) }; assertTrue(Trash.list().isEmpty())
    }
    @Test fun transferConflicts() {
        val a = f("x/a.txt", "1"); f("y/a.txt", "2"); val y = File(r, "y")
        assertEquals(1, FileOps.conflicts(listOf(a), y).size)
        assertEquals(0, FileOps.transfer(listOf(a), y, true, Conflict.SKIP, p)); assertTrue(a.exists())
        FileOps.transfer(listOf(a), y, false, Conflict.KEEP_BOTH, p); assertEquals("1", File(y, "a (1).txt").readText())
        FileOps.transfer(listOf(a), y, true, Conflict.REPLACE, p); assertEquals("1", File(y, "a.txt").readText()); assertFalse(a.exists()); assertEquals("2", Trash.list().single().file.readText())
        fails { FileOps.transfer(listOf(y), File(y, "in").apply { mkdir() }, true, Conflict.KEEP_BOTH, p) }
        FileOps.transfer(listOf(y), r, false, Conflict.KEEP_BOTH, p); assertTrue(File(r, "y (1)/a.txt").exists())
    }
    @Test fun cancelLeavesNoPartial() { val a = f("big", "x".repeat(900_000)); val d = File(r, "o").apply { mkdir() }; var n = 0
        fails { FileOps.transfer(listOf(a), d, false, Conflict.KEEP_BOTH, Progress({ n++ > 3 })) }; assertEquals(0, d.list()!!.size); assertTrue(a.exists()) }
    @Test fun batch() {
        val l = listOf(f("1.jpg", "a"), f("2.jpg", "b"), f("3.jpg", "c")); FileOps.batchRename(FileOps.batchPlan(l, "旅行_", 1, "", "", true)); assertEquals("b", File(r, "旅行_02.jpg").readText())
        // 互换名称也不丢文件
        val a = File(r, "旅行_01.jpg"); val b = File(r, "旅行_02.jpg"); FileOps.batchRename(listOf(a to b.name, b to a.name)); assertEquals("b", a.readText()); assertEquals("a", b.readText())
        assertNotNull(FileOps.batchError(listOf(a to "z", b to "z"))); assertNotNull(FileOps.nameError("a/b"))
    }
    @Test fun searchDupJunk() {
        f("a.txt", "你好世界"); File(r, "g.txt").writeBytes("你好中国".toByteArray(charset("GBK"))); f("b/c.jpg", "same"); f("b/d.png", "same"); f("e.jpg", "diff")
        fun q(n: String, k: Kind?, c: String) = ArrayList<File>().also { o -> Search.find(listOf(r), n, k, c, p) { o += it } }.map { it.name }.sorted()
        assertEquals(listOf("a.txt", "g.txt"), q("", null, "你好")); assertEquals(listOf("c.jpg", "d.png", "e.jpg"), q("", Kind.IMAGE, ""))
        assertEquals(2, Search.duplicates(listOf(r), p).single().size)
        File(r, "b/empty").mkdirs(); f("old.tmp").setLastModified(1000); f("new.tmp"); val j = Search.junk(listOf(r), p).associateBy { it.label }
        assertEquals("old.tmp", j["临时文件"]!!.files.single().name); assertEquals("empty", j["空文件夹"]!!.files.single().name)
        assertEquals(r.walk().filter { it.isFile }.sumOf { it.length() }, Search.space(r, p).kinds.values.sum())
    }
    @Test fun zips() {
        f("文件夹/子/甲.txt", "甲"); f("文件夹/乙.txt", "乙"); val d = File(r, "文件夹"); File(d, "空").mkdir(); val z = File(r, "z.zip")
        Archives.create(listOf(d), z, null, p); assertTrue(Archives.list(z, null).any { it.path == "文件夹/子/甲.txt" }); assertEquals("甲", File(Archives.extractToFolder(z, r, null, p), "文件夹/子/甲.txt").readText())
        val e = File(r, "e.zip"); Archives.create(listOf(d), e, "密码123", p); assertEquals(5, Archives.list(e, null).size)
        try { Archives.extractToFolder(e, r, null, p); fail() } catch (x: NeedPassword) { assertFalse(x.wrong) }
        try { Archives.extractToFolder(e, r, "bad", p); fail() } catch (x: NeedPassword) { assertTrue(x.wrong) }
        assertFalse(File(r, "e").exists()); assertEquals("乙", File(Archives.extractToFolder(e, r, "密码123", p), "文件夹/乙.txt").readText())
        val one = File(r, "one").apply { mkdir() }; assertEquals(1, Archives.extract(z, one, null, setOf("文件夹/子"), p))
        // 路径穿越攻击
        val evil = File(r, "evil.zip"); java.util.zip.ZipOutputStream(evil.outputStream()).use { it.putNextEntry(java.util.zip.ZipEntry("../../hack.txt")); it.write(1); it.closeEntry() }
        fails { Archives.extractToFolder(evil, File(r, "one"), null, p) }; assertFalse(File(r, "hack.txt").exists())
        // Windows GBK 文件名
        val g = File(r, "g.zip"); java.util.zip.ZipOutputStream(g.outputStream(), charset("GBK")).use { it.putNextEntry(java.util.zip.ZipEntry("中文名.txt")); it.write(1); it.closeEntry() }
        assertEquals("中文名.txt", Archives.list(g, null).single().path)
        fails { Archives.list(f("bad.zip", "not a zip"), null) }
    }
    @Test fun otherFormats() {
        val s = f("s.txt", "hello"); val t = File(r, "t.tar.gz"); val seven = File(r, "s.7z")
        org.apache.commons.compress.archivers.tar.TarArchiveOutputStream(java.util.zip.GZIPOutputStream(t.outputStream())).use { o -> o.putArchiveEntry(o.createArchiveEntry(s, "a/s.txt")); o.write(s.readBytes()); o.closeArchiveEntry() }
        assertEquals("hello", File(Archives.extractToFolder(t, r, null, p), "a/s.txt").readText())
        org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(seven, "pw".toCharArray()).use { o -> o.putArchiveEntry(o.createArchiveEntry(s, "s.txt")); o.write(s.readBytes()); o.closeArchiveEntry() }
        try { Archives.extractToFolder(seven, r, null, p); fail() } catch (x: NeedPassword) {}
        try { Archives.extractToFolder(seven, r, "no", p); fail() } catch (x: NeedPassword) {}
        assertEquals("hello", File(Archives.extractToFolder(seven, r, "pw", p), "s.txt").readText())
    }
    @Test fun webServer() {
        val doc = f("a b/文 件.txt", "内容"); f("del.txt"); val secret = tmp.newFile("secret.txt"); val s = WebServer("127.0.0.1", 0, "123456", "<html>"); s.start(5000, true); val base = "http://127.0.0.1:${s.listeningPort}"; var ck = ""
        fun call(u: String, body: ByteArray? = null, dm: Boolean = true): Pair<Int, ByteArray> { val c = URL(base + u).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
            if (ck.isNotEmpty()) c.setRequestProperty("Cookie", ck); if (body != null) { c.requestMethod = "POST"; c.doOutput = true; if (dm) c.setRequestProperty("X-DM", "1"); c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }
            val code = c.responseCode; c.getHeaderField("Set-Cookie")?.let { ck = it.substringBefore(';') }; return code to ((if (code < 400) c.inputStream else c.errorStream)?.readBytes() ?: ByteArray(0)) }
        fun j(vararg k: Pair<String, Any>) = JSONObject(k.toMap()).toString().toByteArray()
        fun e(x: String): String = URLEncoder.encode(x, "UTF-8")
        try {
            assertEquals(401, call("/api/list?path=${e(r.path)}").first); assertEquals(401, call("/file?path=${e(doc.path)}").first); assertEquals(401, call("/api/delete", j("paths" to listOf(doc.path))).first); assertTrue(doc.exists())
            assertEquals(401, call("/api/login", j("pin" to "000000")).first); assertEquals(200, call("/api/login", j("pin" to "123456")).first)
            assertEquals(200, call("/api/list?path=${e(r.path)}").first); assertEquals("内容", String(call("/file?path=${e(doc.path)}").second))
            assertEquals(403, call("/file?path=${e(secret.path)}").first); assertEquals(403, call("/file?path=${e(r.path + "/../secret.txt")}").first); assertEquals(403, call("/api/delete", j("paths" to listOf(secret.path))).first)
            assertEquals(403, call("/api/delete", j("paths" to listOf(r.path + "/del.txt")), dm = false).first); assertTrue(File(r, "del.txt").exists())
            assertEquals(200, call("/api/delete", j("paths" to listOf(r.path + "/del.txt"))).first); assertFalse(File(r, "del.txt").exists()); assertEquals("del.txt", Trash.list().single().origin.name)
            call("/api/delete", j("paths" to listOf(r.path))); assertTrue(r.exists() && doc.exists())
            assertEquals(200, call("/api/restore", j("id" to Trash.list().single().id)).first); assertTrue(File(r, "del.txt").exists())
            val big = ByteArray(3_000_000) { it.toByte() }; repeat(2) { assertEquals(200, call("/api/upload?dir=${e(r.path)}&name=${e("上 传+.bin")}", big).first) }
            assertArrayEquals(big, File(r, "上 传+.bin").readBytes()); assertTrue(File(r, "上 传+ (1).bin").exists()); assertEquals(400, call("/api/upload?dir=${e(r.path)}&name=${e("../x")}", big).first)
            assertEquals(200, call("/api/rename", j("path" to r.path + "/del.txt", "name" to "改名.txt")).first); assertTrue(File(r, "改名.txt").exists())
            val z = call("/zip?path=${e(r.path + "/a b")}"); File(r, "dl.zip").writeBytes(z.second); assertTrue(Archives.list(File(r, "dl.zip"), null).any { it.path == "a b/文 件.txt" })
            repeat(5) { call("/api/login", j("pin" to "1")) }; assertEquals(403, call("/api/login", j("pin" to "123456")).first)
        } finally { s.stop() }
    }
    @Test fun updates() {
        val j = """[{"name":"DM-player-1.9.0.apk"},{"name":"DM-player-1.49.51.apk"},{"name":"DM-player-Setup-2.0.0.exe"},{"name":"说明.md"}]"""
        assertEquals("DM-player-1.49.51.apk", Update.pick(j, "DM-player-", "apk")); assertEquals("DM-player-Setup-2.0.0.exe", Update.pick(j, "DM-player-Setup-", "exe")); assertTrue(Update.cmp("1.10.0", "1.9.9") > 0)
        assertTrue(Update.notes(File("../CHANGELOG.md").readText()).first().items.size > 3)
    }
    /** 手动检查网页用：DM_WEB=1 时开着服务器，直到出现 /tmp/dm-stop */
    @Test fun manualWeb() { Assume.assumeTrue(System.getenv("DM_WEB") == "1"); f("相册/海边.jpg"); f("旧文件.txt"); f("合同.docx"); f("<img src=x onerror=alert(1)>.txt".replace("<", "＜")); File(r, "a&b' x.txt").writeText("q")
        val s = WebServer("127.0.0.1", 8099, "123456", File("src/main/assets/pc.html").readText()); s.start(5000, true); File("/tmp/dm-root").writeText(r.path); while (!File("/tmp/dm-stop").exists()) Thread.sleep(200); s.stop() }
}
