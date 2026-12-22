package com.dm.filemanager
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Pc
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "zh-rCN-w393dp-h852dp-xxhdpi")
class UiTest {
    @get:Rule val c = createEmptyComposeRule(); @get:Rule val tmp = TemporaryFolder(); lateinit var r: File; lateinit var sc: ActivityScenario<MainActivity>
    fun pic(p: String, a: Long, b: Long, day: Int, k: Int) = File(r, p).apply { parentFile!!.mkdirs()
        val m = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(m); val pt = android.graphics.Paint(1)
        pt.shader = android.graphics.LinearGradient(0f, 0f, 0f, 600f, a.toInt(), b.toInt(), android.graphics.Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, 600f, 600f, pt); pt.shader = null
        pt.color = 0xFFFFF3D0.toInt(); cv.drawCircle(150f + k * 60f % 330, 170f, 55f, pt); pt.color = (b and 0x00FFFFFF or 0xFF000000).toInt()
        for (l in 0..2) { pt.color = android.graphics.Color.argb(255, 40 + l * 12, 70 - l * 15, 90 - l * 20); val t = android.graphics.Path(); t.moveTo(0f, 600f); for (x in 0..12) t.lineTo(x * 50f, (380 + l * 65 + 45 * Math.sin(x * .8 + l * 2.0 + k)).toFloat()); t.lineTo(600f, 600f); t.close(); cv.drawPath(t, pt) }
        outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 90, it) }; setLastModified(System.currentTimeMillis() - day * 86400_000L - k * 60000L) }
    @Before fun up() {
        r = tmp.newFolder("sd").canonicalFile
        fun f(p: String, n: Int = 2000, day: Int = 1) = File(r, p).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(n) { (it * 7 + p.length).toByte() }); setLastModified(System.currentTimeMillis() - day * 86400_000L) }
        listOf("Download/报告.pdf", "Download/合同.docx", "Download/安装包.apk", "DCIM/VID_02.mp4", "Music/歌.mp3").forEachIndexed { i, x -> f(x, 90000 * (i * i + 1), i) }
        pic("DCIM/IMG_01.png", 0xFF7FB7E6, 0xFFF7C59F, 0, 1); pic("DCIM/IMG_02.png", 0xFF33415C, 0xFFE07A5F, 0, 4); pic("DCIM/IMG_03.png", 0xFF2A9D8F, 0xFFE9C46A, 1, 2); pic("DCIM/IMG_04.png", 0xFF9D7FD6, 0xFFF4A6C0, 1, 6); pic("Pictures/海边.png", 0xFF4EA5D9, 0xFFCDEBF5, 3, 3)
        File(r, "DCIM/IMG_01.png").copyTo(File(r, "Pictures/旅行 副本.png")); File(r, "Download/合同.docx").copyTo(File(r, "Documents/合同 (1).docx")); File(r, "海边.png").writeBytes(File(r, "Pictures/海边.png").readBytes())
        File(r, "笔记.txt").writeText("第一行\n第二行 hello")
        f("Android/media/com.demo.chat/cache/video_01.tmp", 700000); f("Android/media/com.demo.chat/cache/thumb.bin", 120000); f("Android/media/com.demo.chat/logs/run.log", 60000); f("Android/media/com.demo.chat/Download/update.apk", 300000); f("Android/media/com.old.game/save.dat", 250000); f("com.old.reader.app/book.db", 90000); f("autonavi/map.dat", 180000)
        Roots.list = listOf(r); Archives.create(listOf(File(r, "笔记.txt"), File(r, "DCIM")), File(r, "资料.zip"), null, Progress())
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>(); val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        listOf("com.demo.chat" to "聊天", "com.demo.map" to "地图", "com.demo.note" to "记事本", "com.demo.music" to "音乐", "com.demo.shop" to "购物").forEach { (p, n) -> pm.installPackage(android.content.pm.PackageInfo().apply { packageName = p; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = p; name = n; nonLocalizedLabel = n; sourceDir = File(r, "Download/安装包.apk").path } }) }
        MainVM.testRoots = listOf("内部存储" to r); coil.Coil.setImageLoader((ctx as App).newImageLoader()); sc = ActivityScenario.launch(MainActivity::class.java)
    }
    @After fun down() { sc.close(); MainVM.testRoots = null; Pc.url = null }
    var dumping = false
    /** 界面静止时，一秒内的重组次数应该接近 0；不断增长说明有死循环 */
    fun probe(n: String) { fun k() = androidx.compose.runtime.Recomposer.runningRecomposers.value.map { "${it.state}:${it.changeCount}" }
        val a = k(); c.mainClock.autoAdvance = false; repeat(60) { c.mainClock.advanceTimeByFrame(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }; println("PROBE $n $a -> ${k()}"); c.mainClock.autoAdvance = true }
    fun shot(n: String) { until { true }; repeat(12) { Thread.sleep(250); until { true } }; val d = File("build/shots").apply { mkdirs() }
        var v: android.view.View? = null; sc.onActivity { v = it.window.decorView }; val b = Bitmap.createBitmap(v!!.width, v!!.height, Bitmap.Config.ARGB_8888); c.runOnUiThread { v!!.draw(android.graphics.Canvas(b)) }
        File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    fun until(f: () -> Boolean) { val end = System.currentTimeMillis() + 15000; while (true) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); try { c.waitForIdle() } catch (e: Exception) { probe("hang"); throw e }; if (f()) return; if (System.currentTimeMillis() > end) { if (!dumping) { dumping = true; shot("fail-" + Throwable().stackTrace.first { x -> x.methodName in setOf("files", "tools", "viewers", "search", "more", "space", "appDirs", "darkShots", "recent", "quick", "gate") }.methodName) }; fail("等待超时") }; Thread.sleep(30) } }
    fun wait(t: String) = until { c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    fun gone(t: String) = until { c.onAllNodesWithText(t).fetchSemanticsNodes().isEmpty() }
    fun tap(t: String) { wait(t); c.onAllNodesWithText(t)[0].performClick() }
    fun back() = c.onNodeWithContentDescription("返回").performClick()
    fun tool(t: String) { c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { repeat(4) { swipeUp() } }; tap(t) }

    @Test fun files() {
        wait("内部存储"); shot("01-home"); tap("内部存储"); wait("笔记.txt"); shot("02-list")
        c.onNodeWithText("笔记.txt").performTouchInput { longClick() }; wait("已选 1 项"); shot("03-select")
        tap("删除"); wait("放进回收站"); c.onAllNodesWithText("删除").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); gone("笔记.txt"); assertFalse(File(r, "笔记.txt").exists()); assertEquals(1, Trash.list().size)
        // 复制到另一个文件夹
        c.onNodeWithText("海边.png").performTouchInput { longClick() }; tap("复制"); tap("Documents"); wait("合同 (1).docx"); tap("粘贴"); wait("海边.png"); assertTrue(File(r, "Documents/海边.png").exists())
        // 新建文件夹
        c.onNodeWithContentDescription("更多").performClick(); tap("新建文件夹"); sc.onActivity { it.onBackPressedDispatcher }; probe("dialog"); tap("取消"); File(r, "Documents/新的").mkdir(); c.onNodeWithContentDescription("更多").performClick(); tap("刷新"); wait("新的"); assertTrue(File(r, "Documents/新的").isDirectory)
        c.onNodeWithContentDescription("更多").performClick(); tap("新建标签页"); c.onNodeWithContentDescription("更多").performClick(); tap("双栏显示"); wait("Download"); shot("04-dual")
        c.onNodeWithContentDescription("更多").performClick(); tap("关闭双栏"); c.onNodeWithContentDescription("网格显示").performClick(); tap("内部存储"); wait("Music"); shot("05-grid")
    }
    @Test fun tools() {
        tool("回收站"); wait("回收站是空的"); back(); tool("空间分析"); wait("最大的文件"); shot("06-space"); back(); tool("垃圾清理"); wait("安装包"); shot("07-junk"); back()
        tool("重复文件"); wait("2 份相同"); c.onAllNodesWithText("保留")[1].performClick(); wait("已选 1 项"); c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }; shot("15-dup"); tap("删除"); tap("放进回收站"); until { Trash.list().size == 1 }; back()
        tool("应用管理"); wait("提取APK"); shot("19-apps"); back(); tool("电脑连接"); wait("开启"); shot("08-pc-off"); c.runOnUiThread { Pc.pin = "482915"; Pc.url = "http://192.168.1.23:8080" }; shot("09-pc-on"); back()
    }
    @Test fun space() { tool("空间分析"); wait("最大的文件"); c.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("最大的文件（勾选后可以删除）")); val n = c.onAllNodes(isToggleable()); n[0].performClick(); wait("已选 1 项"); shot("20-space-sel"); tap("删除"); tap("彻底删除"); until { r.walk().count { it.name == "歌.mp3" } == 0 }; assertEquals(0, Trash.list().size) }
    @Test fun appDirs() { tool("应用文件夹"); wait("聊天"); shot("21-appdirs"); tap("聊天"); wait("缓存（2）"); tap("缓存（2）"); shot("22-appdir"); back(); back()
        tool("应用残留"); wait("可能有你的文件"); tap("应用残留（2）"); shot("23-residue"); tap("删除"); tap("放进回收站"); until { !File(r, "autonavi").exists() }; assertTrue(File(r, "Android/media/com.old.game").exists()); assertTrue(File(r, "Android/media/com.demo.chat").exists()) }
    @Test fun recent() { until { c.onAllNodesWithText("最近文件").fetchSemanticsNodes().isNotEmpty() }; tap("最近文件"); wait("今天"); shot("24-recent"); back(); tap("图片"); wait("昨天"); shot("25-photos"); c.onAllNodes(hasClickAction())[4].performClick(); wait("打开方式"); shot("28-viewer") }
    @Test fun quick() { val q = com.dm.filemanager.web.Quick; tool("快传"); fun d(h: String, k: String, n: String) = com.dm.core.QuickTransfer.Device::class.java.getDeclaredConstructor(String::class.java, Int::class.java, String::class.java, String::class.java).apply { isAccessible = true }.newInstance(h, 5000, k, n)
        c.runOnUiThread { q.devices = listOf(d("192.168.1.8", "pc", "DESKTOP-DM · DM download"), d("192.168.1.15", "phone", "SM-S938N · DM player")); q.pairList = listOf("a" to "DESKTOP-DM · DM download") }; wait("DESKTOP-DM"); shot("26-quick")
        c.runOnUiThread { q.devices = emptyList(); q.pairList = emptyList() } }
    @Test fun gate() { c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); assertEquals(0, c.onAllNodesWithText("接收测试版更新").fetchSemanticsNodes().size); val v = "DM文件管理器 v" + BuildConfig.VERSION_NAME
        repeat(6) { c.onNodeWithText(v).performClick() }; assertEquals(0, c.onAllNodesWithText("输入 4 位数字").fetchSemanticsNodes().size)
        sc.onActivity { a -> val vm = androidx.lifecycle.ViewModelProvider(a)[MainVM::class.java]; assertNotNull(vm.tryGate("1234")); assertFalse(vm.gateShown); val k = File("../keystore.properties").takeIf { it.exists() }?.readLines()?.firstOrNull { it.startsWith("gate=") }?.substring(5); Assume.assumeNotNull(k); assertNull(vm.tryGate(k!!)) }; wait("接收测试版更新"); shot("27-about-beta") }
    @Test @Config(qualifiers = "+night") fun darkShots() { until { c.onAllNodesWithText("最近文件").fetchSemanticsNodes().isNotEmpty() }; shot("30-d-home"); tool("重复文件"); wait("2 份相同"); shot("31-d-dup"); back(); tool("空间分析"); wait("最大的文件"); shot("32-d-space"); back(); tool("应用残留"); wait("可能有你的文件"); shot("33-d-residue"); back(); tool("快传"); shot("34-d-quick"); back(); tap("内部存储"); wait("笔记.txt"); shot("35-d-list") }
    @Test fun viewers() {
        tap("内部存储"); tap("笔记.txt"); wait("第一行"); c.onNode(hasSetTextAction()).performTextInput("加一句 "); tap("保存"); until { File(r, "笔记.txt").readText().contains("加一句") }; shot("10-text"); tap("返回")
        tap("资料.zip"); wait("全部解压"); shot("11-zip"); tap("DCIM"); wait("IMG_01.png"); tap("全部解压"); until { File(r, "资料/DCIM/IMG_01.png").exists() }
        repeat(2) { c.runOnUiThread { sc.onActivity { it.onBackPressedDispatcher.onBackPressed() } }; until { true } }; tap("海边.png"); shot("12-image")
    }
    @Test fun search() { c.onNodeWithContentDescription("搜索").performClick(); c.onAllNodes(hasSetTextAction())[0].performTextInput("IMG"); c.onNode(hasText("搜索") and hasClickAction()).performClick(); wait("IMG_01.png"); shot("13-search") }
    @Test @Config(qualifiers = "+night") fun dark() { wait("内部存储"); shot("14-dark") }
    @Test fun more() { c.onNodeWithContentDescription("我的软件").performClick(); wait("DM browser"); shot("16-apps"); back(); c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); shot("17-about")
        for (t in listOf("版本更新内容" to "第一个版本", "使用说明" to "基本操作", "隐私政策" to "会联网的情况", "客服中心" to "联系方式")) { c.onNodeWithText(t.first).performScrollTo().performClick(); wait(t.second); if (t.first == "使用说明") shot("18-help"); back() } }
}
