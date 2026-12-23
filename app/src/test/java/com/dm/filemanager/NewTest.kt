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
    val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    @Test fun pdfAndShrink() { val a = save(scene(1), "a.jpg", 1000); val b = save(scene(2, w = 900, h = 2400), "b.jpg", 1000); val png = File(r, "透明.png").apply { outputStream().use { Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 90, it) } }
        val o = Kit.pdf(listOf(a, b, png), File(r, "x.pdf"), p); o.copyTo(File("build/shots/test.pdf"), true); fails { Kit.pdf(listOf(a, File(r, "没有.jpg")), File(r, "y.pdf"), p) }; assertFalse(File(r, "y.pdf").exists())
        val big = save(scene(5, w = 4000, h = 3000), "大图.jpg", 5 * 86400_000L); val t = Kit.shrink(big, Kit.Level.MID)!!; assertEquals("大图_压缩.jpg", t.name); assertEquals(big.lastModified(), t.lastModified()); val q = BitmapFactory.decodeFile(t.path); assertEquals(1600, q.width); assertEquals(1200, q.height); assertTrue(t.length() < big.length()); assertNull(Kit.shrink(t, Kit.Level.HIGH)); assertEquals(1, r.list()!!.count { it.endsWith("_压缩.jpg") }); fails { Kit.shrink(File(r, "x.pdf"), Kit.Level.LOW) }
        assertEquals(1280 to 720, Kit.box(1920, 1080, 720)); assertEquals(720 to 1280, Kit.box(1080, 1920, 720)); assertEquals(640 to 360, Kit.box(640, 360, 720)) }
    @Test fun backupUsb() { val u = tmp.newFolder("usb").canonicalFile; Roots.list = listOf(r, u); fun f(n: String, s: String) = File(r, n).apply { parentFile!!.mkdirs(); writeText(s); setLastModified(1_760_000_000_000) }
        val a = f("DCIM/Camera/1.jpg", "一"); f("DCIM/2/1.jpg", "二"); f("DCIM/v.mp4", "视频"); f("Pictures/s.png", "图"); f("DCIM/x.txt", "不要"); f("DCIM/.thumbnails/t.jpg", "不要")
        Backup.set(ctx, Backup.Target("usb", u.path, "U 盘")); assertEquals(3, Backup.pending(ctx, r, p).size); val x = Backup.run(ctx, r, false, "我的/手机")!!; assertEquals(3, x.done); assertNull(x.error)
        val got = u.walk().filter { it.isFile }.map { it.relativeTo(u).path to it.readText() }.toMap(); println(got); assertEquals(setOf("一", "二", "视频"), got.values.toSet()); assertTrue(got.keys.all { it.startsWith("DM备份/我的_手机/") && "2025-10" in it }); assertTrue(a.exists()); assertEquals(0, Backup.pending(ctx, r, p).size)
        // 记录丢了也不会重复复制
        ctx.filesDir.listFiles()!!.filter { it.name.startsWith("backup-") }.forEach { it.delete() }; assertEquals(3, Backup.run(ctx, r, false, "我的/手机")!!.done); assertTrue(u.walk().filter { it.isFile }.count() in 3..4)
        Backup.all(ctx, true); assertEquals(1, Backup.run(ctx, r, false, "我的/手机")!!.done); f("DCIM/new.jpg", "新"); Backup.set(ctx, Backup.Target("usb", File(tmp.root, "拔了").path, "U 盘")); val y = Backup.run(ctx, r, false)!!; assertTrue(y.error!!.contains("插好")); Backup.set(ctx, null); Backup.all(ctx, false) }
    @Test fun backupPc() { val q = com.dm.filemanager.web.Quick; val Q = com.dm.core.QuickTransfer::class.java; val got = File(r, "pc").apply { mkdir() }; val key = "ab".repeat(32)
        val store = object : com.dm.core.QuickTransfer.Pairs { override fun id() = "pc1"; override fun key(k: String): String? = if (k == "phone1") key else null; override fun add(a: String, b: String?, c: String) {}; override fun remove(a: String) {} }
        val s = com.dm.core.QuickTransfer("电脑", "pc", got, object : com.dm.core.QuickTransfer.Listener { override fun ask(a: String, b: List<com.dm.core.QuickTransfer.FileInfo>, c: String) = true; override fun progress(a: String, b: String, c: Long, d: Long) {}; override fun file(f: File, a: String) {}; override fun done(a: String, n: Int) {} })
        s.setPairs(store, object : com.dm.core.QuickTransfer.PairListener { override fun pairCode(a: String?, b: String) {}; override fun paired(a: String) {} }); s.start(47991)
        try { ctx.getSharedPreferences("qtpairs", 0).edit().putString("id", "phone1").putString("pairs", org.json.JSONObject().put("pc1", org.json.JSONObject().put("key", key).put("name", "电脑")).toString()).commit(); q.ready(ctx)
            val l = (1..5).map { i -> File(r, "p$i.jpg").apply { writeBytes(ByteArray(i * 40_000) { (it + i).toByte() }) } }; val done = ArrayList<Int>(); val x = q.push("127.0.0.1", s.port, l, { false }, { done += it }) { _, _ -> }
            assertTrue(x.ok); assertEquals(listOf(0, 1, 2, 3, 4), done); l.forEach { assertArrayEquals(it.readBytes(), File(got, it.name).readBytes()) }
            done.clear(); val z = q.push("127.0.0.1", s.port, l, { done.size >= 2 }, { done += it }) { _, _ -> }; assertTrue(z.stopped); println("停止后已发 $done sent=${z.sent}"); assertEquals(z.sent, done.size) } finally { s.stop() } }
    @Test fun lockedPaths() { val root = File(r, "Android"); File(root, "data/com.a/files").mkdirs(); File(r, "secret").writeText("x"); assertEquals(File(root, "data/com.a"), LockedPath.check(root, root.path + "/data/com.a")); listOf("/secret", "/Android", "/Android/data/../../secret", "/Android/media", "/Android/database").forEach { fails { LockedPath.check(root, r.path + it) } }
        java.nio.file.Files.createSymbolicLink(File(root, "data/com.a/link").toPath(), r.toPath()); fails { LockedPath.check(root, root.path + "/data/com.a/link/secret") }; assertFalse(LockedPath.canDelete(root, File(root, "data/com.a"))); assertFalse(LockedPath.canDelete(root, File(root, "data"))); assertTrue(LockedPath.canDelete(root, File(root, "data/com.a/files"))) }
    @Test fun settings() { val sp = ctx.getSharedPreferences("dm", 0); sp.edit().putBoolean("grid", true).putString("style", "green").putInt("sort", 2).putString("marks", "[\"/a\"]").putBoolean("upBeta", true).commit(); val t = Settings.out(ctx); assertFalse(t.contains("upBeta")); sp.edit().clear().commit(); Settings.load(ctx, t); assertTrue(sp.getBoolean("grid", false)); assertEquals("green", sp.getString("style", "")); assertEquals(2, sp.getInt("sort", 0)); assertEquals("[\"/a\"]", sp.getString("marks", ""))
        fails { Settings.load(ctx, "{}") }; fails { Settings.load(ctx, "乱") }; sp.edit().clear().commit(); Settings.load(ctx, """{"app":"DM-files","set":{"grid":"x","sort":99,"style":"??","marks":"no","other":true}}"""); assertTrue(sp.all.isEmpty()) }
    @Test fun pickApps() { fun j(vararg n: String) = org.json.JSONArray(n.map { org.json.JSONObject().put("name", it) }).toString()
        assertEquals("CallTranscript-v3.10.apk", Update.pick(j("CallTranscript-v3.2.apk", "CallTranscript-v3.10.apk", "x.txt"), "CallTranscript-v", "apk")); assertEquals("DM-player-1.49.51.apk", Update.pick(j("DM-player-Setup-1.49.51.exe", "DM-player-1.49.51.apk"), "DM-player-", "apk")) }
    /** 小图会存起来、放进私密文件夹前会清掉；软件自己缓存里的文件（私密文件临时解开的）不留小图 */
    @Test fun thumbs() { val T = com.dm.filemanager.ui.ThumbCache; val a = save(scene(1, w = 4000, h = 3000), "大.jpg", 1000).apply { println("大图 ${length()}"); appendBytes(ByteArray(900_000)) }
        fun get(f: File): File? { return kotlinx.coroutines.runBlocking { T.get(ctx, f) } }
        val t = get(a)!!; assertTrue(t.length() < a.length() / 3); val q = BitmapFactory.decodeFile(t.path); assertEquals(400, q.height); val at = t.lastModified(); assertEquals(t, get(a)); assertEquals(at, t.lastModified())
        T.forget(ctx, a); assertFalse(t.exists()); val inside = File(ctx.cacheDir, "private/x/大.jpg").apply { parentFile!!.mkdirs(); writeBytes(a.readBytes()) }; assertNull(get(inside)); val small = save(scene(2, w = 300, h = 200), "小.jpg", 1000); assertNull(get(small)); assertTrue(File(ctx.cacheDir, "thumbs").list()!!.isEmpty()) }
    /** 自动备份：没新照片、目标不在、刚点过停止，都不开始；条件齐了才开前台服务；三种时机都安排好 */
    @Test fun autoBackup() { val u = tmp.newFolder("usb").canonicalFile; val js = ctx.getSystemService(android.app.job.JobScheduler::class.java); val sh = org.robolectric.Shadows.shadowOf(ctx); MainVM.testRoots = listOf("内部存储" to r)
        try { fun jobs(): Set<Int> { return js.allPendingJobs.map { it.id }.toSet() }
            val f = File(r, "DCIM/1.jpg").apply { parentFile!!.mkdirs(); writeText("一") }; Backup.set(ctx, Backup.Target("usb", u.path, "U 盘")); AutoBackup.plan(ctx); assertTrue(jobs().isEmpty()); assertFalse(AutoBackup.go(ctx))
            Backup.auto(ctx, true); AutoBackup.plan(ctx); assertEquals(setOf(72, 73), jobs()); val job = js.getPendingJob(73)!!; assertEquals(2, job.triggerContentUris!!.size); assertTrue(js.getPendingJob(72)!!.isPersisted); while (sh.nextStartedService != null) {}
            assertTrue(AutoBackup.go(ctx)); val s = sh.nextStartedService; assertEquals("com.dm.filemanager.web.BackupService", s.component!!.className); assertTrue(s.getBooleanExtra("quiet", false))
            Backup.stopByHand(ctx); assertFalse(AutoBackup.go(ctx)); Backup.unhold(ctx); assertTrue(AutoBackup.go(ctx)); Backup.run(ctx, r, true); assertFalse(AutoBackup.go(ctx)); assertTrue(f.exists()); File(r, "DCIM/2.jpg").writeText("二"); assertTrue(AutoBackup.go(ctx))
            Backup.set(ctx, Backup.Target("usb", File(tmp.root, "没插").path, "U 盘")); assertFalse(AutoBackup.go(ctx)); UsbIn().onReceive(ctx, android.content.Intent(android.content.Intent.ACTION_MEDIA_MOUNTED)); assertTrue(74 in jobs())
            Backup.set(ctx, Backup.Target("pc", "pc1", "电脑")); AutoBackup.plan(ctx); assertEquals(android.app.job.JobInfo.NETWORK_TYPE_UNMETERED, js.getPendingJob(72)!!.networkType); Backup.auto(ctx, false); AutoBackup.plan(ctx); assertTrue(jobs().isEmpty()) }
        finally { MainVM.testRoots = null; Backup.set(ctx, null); Backup.auto(ctx, false) } }
}
