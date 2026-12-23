package com.dm.filemanager
import android.graphics.*
import com.dm.filemanager.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewTest {
    @get:Rule val tmp = TemporaryFolder(); lateinit var r: File; val p = Progress()
    @Before fun up() { r = tmp.newFolder("sd").canonicalFile; Roots.list = listOf(r) }
    fun fails(b: () -> Unit): String { try { b() } catch (e: Exception) { return e.message ?: "" }; fail("应该失败"); return "" }

    /** 需要 DM_NATIVE（本机编译的 libarchive）和 DM_RAR（样本文件夹） */
    @Test fun rar() { val dir = System.getenv("DM_RAR")?.let(::File); Assume.assumeTrue(dir?.isDirectory == true && System.getenv("DM_NATIVE") != null)
        val s = File(r, "s").apply { mkdir() }; dir!!.listFiles()!!.filter { it.name.endsWith(".rar") || Regex(".*\\.r\\d\\d").matches(it.name) }.forEach { it.copyTo(File(s, it.name)) }
        fun out(n: String) = Archives.extractToFolder(File(s, n), r, null, p)
        for (f in s.listFiles()!!.sorted()) if (f.name.endsWith(".rar")) println("RAR ${f.name}: " + runCatching { val l = Archives.list(f, null); val o = Archives.extractToFolder(f, r, null, p); "${l.size} 项 ${l.take(4).map { it.path }}，解出 ${o.walk().count { it.isFile }}" }.getOrElse { "× ${it.message} / ${it.cause}" })
        fun crc(f: File) = java.util.zip.CRC32().apply { update(f.readBytes()) }.value
        val v = out("rar5-vols.part2.rar"); assertTrue(v.walk().filter { it.isFile }.count() > 0); val v3 = out("rar3-vols.part1.rar"); println(v.walk().filter { it.isFile }.map { "${it.name} ${it.length()} ${"%08X".format(crc(it))}" }.toList()); println(v3.walk().filter { it.isFile }.map { "${it.name} ${it.length()} ${"%08X".format(crc(it))}" }.toList())
        assertTrue(fails { out("rar5-psw.rar") }.contains("密码")); assertTrue(fails { out("rar5-hpsw.rar") }.contains("密码")); assertTrue(fails { out("rar3-comment-psw.rar") }.contains("密码")); assertTrue(fails { out("rar3-comment-hpsw.rar") }.contains("密码"))
        File(s, "rar5-vols.part2.rar").delete(); assertTrue(fails { out("rar5-vols.part1.rar") }.contains("第 2 卷")); File(s, "bad.rar").writeBytes(File(s, "seektest.rar").readBytes().copyOf(1200)); println(fails { out("bad.rar") })
        val before = r.parentFile!!.walk().map { it.path }.toSet(); runCatching { out("rar5-evil-symlink-traversal.rar") }; assertTrue(r.parentFile!!.walk().none { java.nio.file.Files.isSymbolicLink(it.toPath()) }); assertTrue(before.isNotEmpty())
    }
    @Test fun vault() {
        val big = File(r, "DCIM/大.mp4").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(900_001) { (it * 31 / 7).toByte() }); setLastModified(1_700_000_000_000) }; val data = big.readBytes(); val empty = File(r, "空.txt").apply { createNewFile() }; val edge = File(r, "整.bin").apply { writeBytes(ByteArray(512 * 1024) { 5 }) }
        assertFalse(Vault.exists()); fails { Vault.create("12345") }; val k = Vault.create("abc123"); assertArrayEquals(k, Vault.unlock("abc123")); assertEquals("密码不对", fails { Vault.unlock("abc124") }); fails { Vault.create("other12") }
        listOf(big, empty, edge).forEach { Vault.put(it, k, byteArrayOf(1, 2), p); assertFalse(it.exists()) }
        val (l, bad) = Vault.list(k); assertEquals(3, l.size); assertEquals(0, bad); val i = l.first { it.name == "大.mp4" }; assertArrayEquals(byteArrayOf(1, 2), i.thumb); assertEquals(900_001L, i.size)
        // 存的内容里看不到原文件名；浏览、搜索里也看不到
        assertFalse(String(i.file.readBytes(), Charsets.UTF_8).contains("大.mp4")); assertTrue(FileOps.list(r, SortBy.NAME, false, true).none { it.name == Vault.DIR }); val seen = ArrayList<File>(); Search.walk(r, p) { seen += it }; assertTrue(seen.isEmpty()); fails { Trash.put(i.file) }; fails { Vault.put(i.file, k, null, p) }
        // 换密码、主文件坏了都还能打开
        Vault.setPassword(k, "newpass"); fails { Vault.unlock("abc123") }; File(r, Vault.DIR + "/key.json").writeText("坏"); assertArrayEquals(k, Vault.unlock("newpass"))
        big.parentFile!!.deleteRecursively(); val t = Vault.take(i, k, p); assertEquals(big, t); assertArrayEquals(data, t.readBytes()); assertEquals(1_700_000_000_000, t.lastModified()); assertFalse(i.file.exists())
        l.filter { it !== i }.forEach { x -> Vault.take(x, k, p) }; assertEquals(0L, empty.length()); assertEquals(512 * 1024L, edge.length())
        // 被改过、被截断的文件要报错，不能给出坏内容
        val e = Vault.put(t, k, null, p); val raw = e.readBytes(); e.writeBytes(raw.clone().also { it[raw.size / 2] = (it[raw.size / 2] + 1).toByte() }); val x = Vault.list(k).first[0]; assertTrue(fails { Vault.take(x, k, p) }.contains("损坏")); assertTrue(e.exists()); assertTrue(r.walk().none { it.name.startsWith(".dm-tmp") })
        e.writeBytes(raw.copyOf(raw.size - 300_000)); fails { Vault.take(x, k, p) }; e.writeBytes(raw); assertArrayEquals(data, Vault.take(x, k, p).readBytes())
        // 中途取消：原文件还在，没有半成品
        var n = 0; fails { Vault.put(big, k, null, Progress({ n++ > 3 })) }; assertArrayEquals(data, big.readBytes()); assertTrue(File(r, Vault.DIR).list()!!.none { it.endsWith(".part") || it.endsWith(".dmv") })
        val old = Vault.startOver(); assertTrue(File(old, "key.bak").isFile); assertFalse(Vault.exists())
    }
    fun scene(seed: Int, blur: Boolean = false, shift: Float = 0f, w: Int = 1600, h: Int = 1200): Bitmap { val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(m); val rd = java.util.Random(seed.toLong()); val pt = Paint(1); c.drawColor(Color.rgb(90 + rd.nextInt(80), 120, 150))
        repeat(60) { pt.color = Color.rgb(rd.nextInt(256), rd.nextInt(256), rd.nextInt(256)); val x = rd.nextFloat() * w + shift; val y = rd.nextFloat() * h; val s = 30 + rd.nextFloat() * 260; if (it % 2 == 0) c.drawRect(x, y, x + s, y + s * .7f, pt) else c.drawCircle(x, y, s / 2, pt) }
        if (!blur) return m; val t = Bitmap.createScaledBitmap(m, w / 40, h / 40, true); return Bitmap.createScaledBitmap(t, w, h, true) }
    fun save(m: Bitmap, n: String, ago: Long) = File(r, n).apply { parentFile!!.mkdirs(); outputStream().use { m.compress(Bitmap.CompressFormat.JPEG, 88, it) }; setLastModified(System.currentTimeMillis() - ago) }
    @Test fun photos() { val a = save(scene(1), "DCIM/a.jpg", 1000); val a2 = save(scene(1, shift = 8f), "DCIM/a2.jpg", 5000); val b = save(scene(2), "DCIM/b.jpg", 9000); val z = save(scene(3, true), "DCIM/z.jpg", 9000); val s1 = save(scene(4), "Pictures/Screenshots/s1.jpg", 40 * 86400_000L); save(scene(4), "Pictures/Screenshots/s2.jpg", 1000)
        val flat = (1..2).map { save(Bitmap.createBitmap(1500, 1500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }, "DCIM/黑$it.jpg", 1000) }
        val imgs = r.walk().filter { it.isFile }.toList(); val q = Photos.quick(imgs, emptyList()); assertEquals(listOf(s1), q.shots); val cache = File(r, "c.txt"); var steps = 0
        val l = Photos.looks(q.photos + flat, cache, p) { _, _ -> steps++ }; l.forEach { (f, k) -> println("PHOTO ${f.name} sharp=${k.sharp} flat=${k.flat} hash=${java.lang.Long.toHexString(k.hash)}") }
        val g = Photos.similar(l, p); assertEquals(1, g.size); assertEquals(setOf(a, a2), g[0].toSet()); assertEquals(listOf(z), Photos.blurred(l)); assertTrue(b.exists())
        val again = Photos.looks((q.photos + flat).distinct(), cache, p) { _, _ -> }; assertEquals(l.mapValues { it.value.hash }, again.mapValues { it.value.hash }); assertEquals(l[a]!!.w, again[a]!!.w) }
    @Test fun tidy() { val d = File(r, "Download"); fun f(n: String, ago: Long = 86400_000L * 2) = File(d, n).apply { parentFile!!.mkdirs(); writeText(n); setLastModified(System.currentTimeMillis() - ago) }
        f("a.jpg"); f("b.pdf"); f("c.unknown"); f("d.mp4.crdownload"); f("e.mp4"); f("e.mp4.part"); f("new.jpg", 1000); f("夹/x.jpg"); f("图片/a.jpg").writeText("旧"); f("today.zip", 3600_000L); val log = File(r, "log.json")
        assertEquals(2, Tidy.run(d, log, 86400_000L, true)); assertEquals("旧", File(d, "图片/a.jpg").readText()); assertEquals("a.jpg", File(d, "图片/a (1).jpg").readText()); assertTrue(File(d, "文档/b.pdf").exists()); listOf("c.unknown", "e.mp4", "new.jpg", "夹/x.jpg", "today.zip").forEach { assertTrue(it, File(d, it).exists()) }
        assertEquals(1, Tidy.run(d, log, 120_000L, false)); assertEquals(0, Tidy.run(d, log, 120_000L, false)); val h = Tidy.history(log); assertEquals(listOf(1, 2), h.map { it.moves.size })
        assertEquals(2, Tidy.undo(h[1], log)); assertTrue(File(d, "a.jpg").exists() && File(d, "b.pdf").exists()); assertFalse(File(d, "文档").exists()); assertEquals("旧", File(d, "图片/a.jpg").readText()); assertEquals(1, Tidy.history(log).size) }
}
