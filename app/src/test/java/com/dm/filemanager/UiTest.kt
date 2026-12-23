package com.dm.filemanager
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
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
        f("Android/media/com.demo.chat/cache/video_01.tmp", 700000); f("Android/media/com.demo.chat/cache/thumb.bin", 120000); f("Android/media/com.demo.chat/logs/run.log", 60000); f("Android/media/com.demo.chat/.config/账号.dat", 40000); f("Android/media/com.demo.chat/Download/update.apk", 300000); f("Android/media/com.old.game/save.dat", 250000); f("com.old.reader.app/book.db", 90000); f("autonavi/map.dat", 180000)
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
    fun until(f: () -> Boolean) { val end = System.currentTimeMillis() + 15000; while (true) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); try { c.waitForIdle() } catch (e: Exception) { probe("hang"); throw e }; if (f()) return; if (System.currentTimeMillis() > end) { if (!dumping) { dumping = true; shot("fail-" + (Throwable().stackTrace.firstOrNull { x -> x.className.endsWith("UiTest") && x.methodName !in setOf("until", "wait", "tap", "gone", "shot", "back", "tool") }?.methodName ?: "x")) }; fail("等待超时") }; Thread.sleep(30) } }
    fun wait(t: String) = until { c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    fun gone(t: String) = until { c.onAllNodesWithText(t).fetchSemanticsNodes().isEmpty() }
    fun tap(t: String) { wait(t); c.onAllNodesWithText(t)[0].performClick() }
    fun back() = c.onNodeWithContentDescription("返回").performClick()
    fun tool(t: String) { c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { repeat(5) { swipeUp() } }; tap(t) }

    fun vm(): MainVM { var v: MainVM? = null; sc.onActivity { a -> v = androidx.lifecycle.ViewModelProvider(a)[MainVM::class.java] }; return v!! }
    /** 进文件夹、看文件再返回，要回到原来的位置；双栏左选右显示 */
    @Test fun backKeepsPlace() { File(r, "多").mkdir(); repeat(60) { File(r, "多/文件夹%02d".format(it)).mkdir() }; File(r, "多/文件夹45/内").mkdirs(); val v = vm(); c.runOnUiThread { v.openDir(File(r, "多")) }; wait("文件夹00")
        fun list() = c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
        list().performScrollToNode(hasText("文件夹45")); until { true }; val y = c.onNodeWithText("文件夹45").fetchSemanticsNode().positionInRoot.y; tap("文件夹45"); wait("内"); gone("文件夹44"); c.runOnUiThread { v.back() }; wait("文件夹45"); until { true }
        assertEquals(y, c.onNodeWithText("文件夹45").fetchSemanticsNode().positionInRoot.y, 2f); assertEquals(0, c.onAllNodesWithText("文件夹00").fetchSemanticsNodes().size)
        // 长按最下面能看到的一个，操作栏出来后仍然看得见
        val low = (0..59).map { "文件夹%02d".format(it) }.last { n -> c.onAllNodesWithText(n).fetchSemanticsNodes().any { it.boundsInRoot.bottom < 2520 } }; c.onNodeWithText(low).performTouchInput { longClick() }; wait("已选 1 项"); repeat(20) { Thread.sleep(30); until { true } }
        assertTrue(c.onNodeWithText(low).fetchSemanticsNode().boundsInRoot.bottom < c.onNodeWithText("移动").fetchSemanticsNode().boundsInRoot.top); c.runOnUiThread { v.back(); v.openDir(r); v.toggleDual() }
        wait("点左边的文件夹"); tap("多"); wait("文件夹00"); assertEquals(r, v.panes[0].tab.dir); assertEquals(File(r, "多"), v.panes[1].tab.dir); c.runOnUiThread { v.toggleDual() }; assertEquals(File(r, "多"), v.panes[0].tab.dir) }
    /** 删完马上消失：图片分类和下载文件夹 */
    @Test fun deleteRefresh() { val v = vm(); tap("图片"); wait("昨天"); val f = File(r, "DCIM/IMG_03.png")
        fun seen(x: String) = c.onAllNodesWithContentDescription(x).fetchSemanticsNodes().size
        until { seen("IMG_03.png") == 1 }; c.runOnUiThread { v.trash(listOf(f)) }; until { seen("IMG_03.png") == 0 && seen("IMG_01.png") == 1 }; assertFalse(f.exists()); back()
        tap("下载"); wait("合同.docx"); c.onNodeWithText("合同.docx").performTouchInput { longClick() }; tap("删除"); wait("放进回收站"); c.onAllNodesWithText("删除").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); gone("合同.docx"); assertFalse(File(r, "Download/合同.docx").exists()) }
    /** 收完打开文件夹：直接进子文件夹，看得见刚收到的文件 */
    @Test fun quickOpen() { val q = com.dm.filemanager.web.Quick; val v = vm(); fun g(p: String) = File(r, "Download/DM/$p").apply { parentFile!!.mkdirs(); writeText(p) }
        repeat(40) { g("视频/旧%02d.mp4".format(it)) }; val a = g("视频/新片.mp4"); val b = g("图片/新图.png")
        c.runOnUiThread { q.arrived = "电脑" to listOf(a) }; tap("打开文件夹"); wait("新片.mp4"); assertEquals(a.parentFile, v.panes[0].tab.dir); shot("47-reveal")
        c.runOnUiThread { q.arrived = "电脑" to listOf(a, b) }; wait("视频（1）"); tap("图片（1）"); wait("新图.png"); assertEquals(b.parentFile, v.panes[0].tab.dir); assertNull(q.arrived) }
    @Test fun updateFlow() { val v = vm(); val n = Update.Info("9.9.9", true, "http://127.0.0.1:1/x.apk", listOf(Update.Note("9.9.9", "", listOf("自动更新更方便", "连接按钮更清楚"))))
        c.runOnUiThread { v.update = n; v.up = Up.READY; v.askUp = true }; wait("立即安装"); shot("40-updialog"); tap("以后再说"); gone("立即安装"); c.runOnUiThread { v.up = Up.LOADING; v.upPart = 0.3f; v.askUp = true }; wait("正在下载 30%"); tap("后台下载"); gone("后台下载"); c.runOnUiThread { v.up = Up.READY }; c.onNodeWithContentDescription("关于").performClick(); wait("9.9.9 已下载好"); shot("41-about-ready")
        c.runOnUiThread { v.up = Up.LOADING; v.upPart = 0.46f }; wait("46%"); shot("42-about-load"); c.runOnUiThread { v.up = Up.FOUND }; tap("下载"); wait("下载中断了"); c.runOnUiThread { v.update = null; v.up = Up.LATEST }; wait("已经是最新版"); shot("43-about-latest") }
    @Test fun usageGuide() { sc.onActivity { a -> a.setContentView(androidx.compose.ui.platform.ComposeView(a).apply { setContent { com.dm.filemanager.ui.DMTheme("default") { com.dm.filemanager.ui.UsageGuide {} } } }) }; wait("允许受限制的设置") }
    @Test fun welcome() { c.runOnUiThread { vm().granted = false }; wait("去打开权限"); shot("44-welcome") }
    /** 发给用户看的界面图 */
    @Test fun look() { until { c.onAllNodesWithText("最近文件").fetchSemanticsNodes().isNotEmpty() }; val v = vm(); val sw = { c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { repeat(5) { swipeUp() } }; Unit }
        for (st in listOf("default", "dark", "green")) { c.runOnUiThread { v.pickStyle(st) }; shot("n-home-$st") }
        sw(); shot("n-home2-green"); c.runOnUiThread { v.pickStyle("default") }; shot("n-home2-default")
        c.runOnUiThread { v.openDir(r) }; wait("笔记.txt"); shot("n-list"); c.onNodeWithText("资料.zip").performTouchInput { longClick() }; wait("已选 1 项"); shot("n-select"); c.runOnUiThread { v.back(); v.toggleGrid() }; shot("n-grid"); c.runOnUiThread { v.toggleGrid(); v.toggleDual() }; wait("点左边的文件夹"); c.onAllNodesWithText("DCIM")[0].performClick(); wait("IMG_01.png"); shot("n-dual"); c.runOnUiThread { v.toggleDual() }
        c.runOnUiThread { v.stack.clear(); v.stack += Screen.About }; wait("风格"); shot("n-about"); c.runOnUiThread { v.pickStyle("dark") }; shot("n-about-dark"); c.runOnUiThread { v.pickStyle("default") }
        sc.onActivity { a -> a.setContentView(androidx.compose.ui.platform.ComposeView(a).apply { setContent { com.dm.filemanager.ui.DMTheme("default") { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF6B7280)), androidx.compose.ui.Alignment.Center) { com.dm.filemanager.ui.PinPad("12", null, {}, {}) } } } }) }; wait("请输入密码"); shot("n-pin")
    }
    @Test fun files() {
        wait("内部存储"); shot("01-home"); tap("内部存储"); wait("笔记.txt"); shot("02-list")
        c.onNodeWithText("笔记.txt").performTouchInput { longClick() }; wait("已选 1 项"); shot("03-select")
        tap("删除"); wait("放进回收站"); c.onAllNodesWithText("删除").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); gone("笔记.txt"); assertFalse(File(r, "笔记.txt").exists()); assertEquals(1, Trash.list().size)
        // 复制到另一个文件夹
        c.onNodeWithText("海边.png").performTouchInput { longClick() }; tap("复制"); tap("Documents"); wait("合同 (1).docx"); tap("粘贴"); wait("海边.png"); assertTrue(File(r, "Documents/海边.png").exists())
        // 新建文件夹
        c.onNodeWithContentDescription("更多").performClick(); tap("新建文件夹"); sc.onActivity { it.onBackPressedDispatcher }; probe("dialog"); tap("取消"); File(r, "Documents/新的").mkdir(); c.onNodeWithContentDescription("更多").performClick(); tap("刷新"); wait("新的"); assertTrue(File(r, "Documents/新的").isDirectory)
        c.onNodeWithContentDescription("更多").performClick(); tap("新建标签页"); c.onNodeWithContentDescription("更多").performClick(); tap("双栏显示"); wait("Download"); c.onNodeWithContentDescription("更多").performClick(); tap("关闭双栏"); wait("合同 (1).docx"); c.onNodeWithContentDescription("网格显示").performClick(); tap("内部存储"); wait("Music")
    }
    @Test fun tools() {
        tool("回收站"); wait("回收站是空的"); back(); tool("空间分析"); wait("最大的文件"); shot("06-space"); back(); tool("垃圾清理"); wait("安装包"); shot("07-junk"); back()
        tool("重复文件"); wait("2 份相同"); c.onAllNodesWithText("保留")[1].performClick(); wait("已选 1 项"); c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }; shot("15-dup"); tap("删除"); tap("放进回收站"); until { Trash.list().size == 1 }; back(); tool("回收站"); wait("1 项在回收站"); shot("45-trash"); back()
        tool("应用管理"); wait("提取APK"); shot("19-apps"); back(); tool("电脑连接"); wait("开启"); shot("08-pc-off"); c.runOnUiThread { Pc.pin = "482915"; Pc.url = "http://192.168.1.23:8080" }; shot("09-pc-on"); back()
    }
    @Test fun space() { tool("空间分析"); wait("最大的文件"); c.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("最大的文件（勾选后可以删除）")); val n = c.onAllNodes(isToggleable()); n[0].performClick(); wait("已选 1 项"); shot("20-space-sel"); tap("删除"); tap("彻底删除"); until { r.walk().count { it.name == "歌.mp3" } == 0 }; assertEquals(0, Trash.list().size) }
    @Test fun appDirs() { val ao = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>(); org.robolectric.Shadows.shadowOf(ao.getSystemService(android.app.AppOpsManager::class.java)).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ao.packageName, android.app.AppOpsManager.MODE_IGNORED); tool("应用文件夹"); wait("聊天"); assertEquals(0, c.onAllNodesWithText("现在只显示安装包大小").fetchSemanticsNodes().size); shot("21-appdirs"); tap("完整大小"); wait("允许受限制的设置"); val it0 = org.robolectric.Shadows.shadowOf(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()); tap("打开应用信息"); until { true }; assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", it0.nextStartedActivity.action); tap("打开权限页面"); until { true }; assertEquals("android.settings.USAGE_ACCESS_SETTINGS", it0.nextStartedActivity.action); tap("关闭"); gone("打开应用信息"); tap("聊天"); wait("能在这里删的"); wait("这部分被系统锁住"); shot("22-appdir"); c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performScrollToNode(hasText("账号.dat")); wait("隐藏"); shot("46-appdir2"); back(); back()
    }
    @Test fun recent() { until { c.onAllNodesWithText("最近文件").fetchSemanticsNodes().isNotEmpty() }; tap("最近文件"); wait("今天"); shot("24-recent"); back(); tap("图片"); wait("昨天"); shot("25-photos"); c.onAllNodes(hasClickAction())[4].performClick(); wait("移动"); shot("28-viewer"); tap("更多"); wait("打开方式"); tap("详情") }
    @Test fun quick() { val q = com.dm.filemanager.web.Quick; c.onNodeWithContentDescription("快传").performClick(); fun d(h: String, k: String, n: String) = com.dm.core.QuickTransfer.Device::class.java.getDeclaredConstructor(String::class.java, Int::class.java, String::class.java, String::class.java).apply { isAccessible = true }.newInstance(h, 5000, k, n)
        c.runOnUiThread { q.devices = listOf(d("192.168.1.8", "pc", "DESKTOP-DM · DM download"), d("192.168.1.15", "phone", "SM-S938N · DM player")); q.pairList = listOf("a" to "DESKTOP-DM · DM download"); q.ids = mapOf("192.168.1.8:5000" to "a", "192.168.1.15:5000" to "b") }; wait("DESKTOP-DM"); wait("发文件"); assertEquals(1, c.onAllNodesWithText("连接").fetchSemanticsNodes().size); shot("26-quick")
        c.runOnUiThread { q.devices = emptyList(); q.pairList = emptyList() } }
    @Test fun gate() { c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); assertEquals(0, c.onAllNodesWithText("接收测试版更新").fetchSemanticsNodes().size); val v = "DM文件管理器 v" + BuildConfig.VERSION_NAME
        repeat(6) { c.onNodeWithText(v).performClick() }; assertEquals(0, c.onAllNodesWithText("输入 4 位数字").fetchSemanticsNodes().size)
        sc.onActivity { a -> val vm = androidx.lifecycle.ViewModelProvider(a)[MainVM::class.java]; assertNotNull(vm.tryGate("1234")); assertFalse(vm.gateShown); val k = File("../keystore.properties").takeIf { it.exists() }?.readLines()?.firstOrNull { it.startsWith("gate=") }?.substring(5); Assume.assumeNotNull(k); assertNull(vm.tryGate(k!!)) }; wait("接收测试版更新"); shot("27-about-beta") }
    @Test @Config(qualifiers = "+night") fun darkShots() { until { c.onAllNodesWithText("最近文件").fetchSemanticsNodes().isNotEmpty() }; shot("30-d-home"); tool("重复文件"); wait("2 份相同"); shot("31-d-dup"); back(); tool("空间分析"); wait("最大的文件"); shot("32-d-space"); back(); c.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { repeat(5) { swipeDown() } }; c.onNodeWithContentDescription("快传").performClick(); shot("34-d-quick"); back(); tap("内部存储"); wait("笔记.txt"); shot("35-d-list") }
    @Test fun viewers() {
        tap("内部存储"); tap("笔记.txt"); wait("第一行"); c.onNode(hasSetTextAction()).performTextInput("加一句 "); tap("保存"); until { File(r, "笔记.txt").readText().contains("加一句") }; shot("10-text"); back()
        tap("资料.zip"); wait("全部解压"); shot("11-zip"); tap("DCIM"); wait("IMG_01.png"); tap("全部解压"); until { File(r, "资料/DCIM/IMG_01.png").exists() }
        repeat(2) { c.runOnUiThread { sc.onActivity { it.onBackPressedDispatcher.onBackPressed() } }; until { true } }; tap("海边.png"); shot("12-image")
    }
    @Test fun search() { c.onNodeWithContentDescription("搜索").performClick(); c.onAllNodes(hasSetTextAction())[0].performTextInput("IMG"); c.onNode(hasText("搜索") and hasClickAction()).performClick(); wait("IMG_01.png"); shot("13-search") }
    @Test @Config(qualifiers = "+night") fun dark() { wait("内部存储"); shot("14-dark") }
    @Test fun more() { c.onNodeWithContentDescription("我的软件").performClick(); wait("DM browser"); wait("通话记录文案"); shot("16-apps"); back(); c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); shot("17-about")
        for (t in listOf("版本更新内容" to "正在用", "使用说明" to "基本操作", "隐私政策" to "会联网的情况", "客服中心" to "联系方式")) { c.onNodeWithText(t.first).performScrollTo().performClick(); wait(t.second); if (t.first == "使用说明") shot("18-help"); back() } }
    /** 私密文件夹：设密码、放进去、看、取出、锁上 */
    @Test fun vault() { val v = vm(); val f = File(r, "DCIM/IMG_01.png"); val raw = f.readBytes(); c.onNodeWithText("私密文件夹").performScrollTo().performClick(); wait("设置一个密码"); shot("50-vault-new")
        fun type(i: Int, t: String) = c.onAllNodes(hasSetTextAction())[i].performTextInput(t)
        type(0, "abc12"); type(1, "abc12"); tap("创建"); wait("至少 6 位"); type(0, "3"); tap("创建"); wait("不一样"); type(1, "3"); tap("创建"); wait("还没有私密文件")
        c.runOnUiThread { v.toVault(listOf(f, File(r, "DCIM/VID_02.mp4"), File(r, "Download/报告.pdf"), File(r, "DCIM/IMG_04.png"))) }; wait("放进 4 项"); tap("放进去"); until { c.onAllNodesWithContentDescription("IMG_01.png").fetchSemanticsNodes().isNotEmpty() }; assertFalse(f.exists()); assertTrue(v.recent.none { it == f }); shot("51-vault")
        c.onNodeWithContentDescription("IMG_01.png").performClick(); wait("详情"); assertEquals(0, c.onAllNodesWithText("分享").fetchSemanticsNodes().size); assertTrue(v.vaultTemp.walk().any { it.name == "IMG_01.png" }); c.runOnUiThread { v.back() }; until { v.stack.last() == Screen.Vault }
        c.onNodeWithContentDescription("IMG_01.png").performTouchInput { longClick() }; wait("已选 1 项"); shot("52-vault-sel"); tap("取出"); until { f.exists() }; assertArrayEquals(raw, f.readBytes()); until { v.job == null }
        c.runOnUiThread { v.back() }; until { v.vaultKey == null && !v.vaultTemp.exists() }; c.onNodeWithText("私密文件夹").performScrollTo().performClick(); wait("输入密码打开"); shot("53-vault-lock"); type(0, "wrong1"); tap("打开"); wait("密码不对"); c.onAllNodes(hasSetTextAction())[0].performTextClearance(); type(0, "abc123"); tap("打开"); until { v.vaultItems?.size == 3 } }
    @Test fun photoClean() { File(r, "Pictures/Screenshots/Screenshot_1.png").apply { parentFile!!.mkdirs(); writeBytes(File(r, "DCIM/IMG_04.png").readBytes()); setLastModified(System.currentTimeMillis() - 50 * 86400_000L) }
        File(r, "DCIM/IMG_01.png").let { a -> File(r, "DCIM/IMG_01b.png").apply { writeBytes(a.readBytes() + ByteArray(3)); setLastModified(a.lastModified() - 5000) } }
        c.onNodeWithText("照片清理").performScrollTo().performClick(); wait("张相似"); shot("54-photos"); tap("每组只留第一张"); wait("已选"); shot("55-photos-sel"); tap("旧截图 1"); until { c.onAllNodesWithContentDescription("选 Screenshot_1.png").fetchSemanticsNodes().isNotEmpty() }; c.onNodeWithContentDescription("选 Screenshot_1.png").performClick(); wait("已选 1 项"); shot("56-shots"); tap("删除"); tap("放进回收站"); wait("没有 30 天前的截图"); assertFalse(File(r, "Pictures/Screenshots/Screenshot_1.png").exists()) }
    @Test fun tidyPage() { val v = vm(); c.onNodeWithText("整理下载").performScrollTo().performClick(); wait("现在整理"); shot("57-tidy"); tap("现在整理"); until { File(r, "Download/文档/合同.docx").exists() }; wait("撤销"); shot("58-tidy-done"); tap("撤销"); until { File(r, "Download/合同.docx").exists() }; until { v.job == null }; c.onNodeWithContentDescription("自动整理").performClick(); until { v.tidyAuto && File(r, "Download/安装包/安装包.apk").exists() } }
    @Test @Config(qualifiers = "+night") fun newDark() { c.onNodeWithText("私密文件夹").performScrollTo(); shot("59-d-home"); c.onNodeWithText("照片清理").performScrollTo().performClick(); wait("张相似"); shot("60-d-photos") }
    @Test fun kit() { val v = vm(); c.onNodeWithText("图片工具").performScrollTo().performClick(); wait("图片合成 PDF"); shot("61-kit"); tap("图片合成 PDF"); wait("选要合成的图片"); until { c.onAllNodesWithContentDescription("IMG_01.png").fetchSemanticsNodes().isNotEmpty() }
        listOf("IMG_02.png", "IMG_01.png").forEach { c.onNodeWithContentDescription(it).performClick() }; wait("合成 PDF（2 张）"); shot("62-kit-pick"); tap("合成 PDF（2 张）"); until { File(r, "Documents").listFiles()!!.any { it.name.endsWith(".pdf") } }; until { v.stack.last() is Screen.Pdf }; c.runOnUiThread { v.back(); v.back() }
        tap("把图片压小"); until { c.onAllNodesWithContentDescription("IMG_01.png").fetchSemanticsNodes().isNotEmpty() }; c.onNodeWithContentDescription("IMG_01.png").performClick(); tap("压缩 1 个"); wait("看不出差别"); shot("63-kit-small"); tap("开始压缩"); until { v.job == null && v.message == null } }
    @Test fun backupPage() { val u = File(tmp.root, "usb").apply { mkdir() }.canonicalFile; MainVM.testRoots = listOf("内部存储" to r, "三星 U 盘" to u); val v = vm(); c.runOnUiThread { v.checkAccess() }; wait("三星 U 盘"); tool("照片备份"); wait("还没选备份到哪里"); shot("64-bak"); tap("选择备份到哪里"); wait("三星 U 盘"); shot("65-bak-pick"); tap("三星 U 盘"); wait("个没备份"); c.onNodeWithContentDescription("自动备份").performClick(); wait("还差一步"); shot("66-bak-ready")
        Thread { Backup.run(androidx.test.core.app.ApplicationProvider.getApplicationContext(), r, false, "手机") }.start(); wait("都备份好了"); shot("67-bak-done"); assertTrue(u.walk().any { it.name == "IMG_01.png" }) }
    @Test fun lockedAndSettings() { val v = vm(); c.runOnUiThread { v.push(Screen.Locked(Locked.ROOT, "锁住的文件夹")) }; wait("安装 Shizuku"); shot("68-locked")
        c.runOnUiThread { val list = mapOf("/data" to arrayOf("d|0|0|com.demo.chat", "d|0|0|com.no.app"), "/data/com.demo.chat" to arrayOf("d|0|0|files", "f|2048|1760000000000|视频.mp4", "f|5|1760000000000|a.txt")); val src = File(r, "笔记.txt")
            Locked.svc = object : ILocked.Stub() { override fun destroy() {}; override fun list(p: String, f: Int) = (list[p.removePrefix(Locked.ROOT)] ?: emptyArray()).drop(f).toTypedArray(); override fun open(p: String) = android.os.ParcelFileDescriptor.open(src, android.os.ParcelFileDescriptor.MODE_READ_ONLY); override fun delete(p: String) = true }; Locked.state = Locked.St.READY }
        tap("应用数据（data）"); wait("聊天"); shot("69-locked-apps"); tap("聊天"); wait("a.txt"); shot("70-locked-files"); tap("a.txt"); wait("这里只能看"); c.runOnUiThread { v.back() }; c.onNodeWithText("a.txt").performTouchInput { longClick() }; tap("拷到下载"); until { File(r, "Download/应用文件/聊天/a.txt").exists() }
        c.runOnUiThread { Locked.svc = null; Locked.state = Locked.St.OFF; while (v.stack.size > 1) v.back(); v.push(Screen.Settings) }; wait("备份设置"); shot("71-settings"); tap("备份设置"); until { File(r, "Download/DM备份").list()?.isNotEmpty() == true } }
    @Test fun widget() { val a = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>(); sc.onActivity { x -> val w = Widget.views(a).apply(x, android.widget.FrameLayout(x)); val W = 1000; val H = 330; w.measure(android.view.View.MeasureSpec.makeMeasureSpec(W, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(H, android.view.View.MeasureSpec.EXACTLY)); w.layout(0, 0, W, H); val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); w.draw(android.graphics.Canvas(b)); File("build/shots/72-widget.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 90, o) } }
        val v = vm(); c.runOnUiThread { v.jump("quick") }; assertEquals(Screen.Quick, v.stack.last()) }
    /** 各页面样子：首页下半截、双栏、网格、护眼绿 */
    private fun looks(k: String) { val v = vm(); until { v.recent.isNotEmpty() }; shot("80$k-home"); c.onNodeWithText("回收站").performScrollTo(); shot("81$k-home2"); c.runOnUiThread { v.openDir(r); v.newTab(v.panes[0]); v.toggleGrid() }; wait("DCIM"); shot("82$k-grid"); c.runOnUiThread { v.closeTab(v.panes[0], 0); v.toggleGrid(); v.toggleDual() }; wait("点左边的文件夹"); tap("DCIM"); wait("IMG_01.png"); shot("83$k-dual"); c.runOnUiThread { v.toggleDual() } }
    @Test fun looksLight() = looks("a")
    @Test @Config(qualifiers = "+night") fun looksDark() = looks("b")
    @Test fun looksGreen() { val v = vm(); c.runOnUiThread { v.pickStyle("green") }; looks("c"); c.runOnUiThread { v.pickStyle("auto") } }
    /** 很亮的竖图也看得清操作栏；复制后能粘贴到别的文件夹 */
    @Test fun viewerCopy() { val f = File(r, "Pictures/白.png"); Bitmap.createBitmap(1179, 2556, Bitmap.Config.ARGB_8888).let { b -> b.eraseColor(-1); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }; val v = vm(); c.runOnUiThread { v.push(Screen.Images(listOf(f), 0)) }; wait("复制"); shot("29-viewer-white")
        tap("复制"); wait("粘贴"); assertEquals(Screen.Browser, v.stack.last()); tap("Music"); wait("歌.mp3"); tap("粘贴"); until { File(r, "Music/白.png").exists() }; assertTrue(f.exists()) }
    /** 上传日志：先说明，同意后传到仓库；密钥不对、没带钥匙都说清楚 */
    @Test fun uploadLog() { val v = vm(); var got = ""; var code = 201; val s = object : fi.iki.elonen.NanoHTTPD("127.0.0.1", 0) { override fun serve(x: IHTTPSession): Response { val b = ByteArray(x.headers["content-length"]!!.toInt()); java.io.DataInputStream(x.inputStream).readFully(b); got = x.method.name + " " + x.uri + " " + String(b); return newFixedLengthResponse(if (code == 201) Response.Status.CREATED else Response.Status.UNAUTHORIZED, "application/json", "{}") } }; s.start()
        try { com.dm.core.LogUpload.api = "http://127.0.0.1:${s.listeningPort}"; v.logKey = { com.dm.core.LogUpload.builtin("P2hRHAMre8mtOhJ7bxNgPyY8k1aXj7KD4rD79pVrF86/wMv6qk4AA7PGcjBSAgBOWl4PnfliIrGt15its7kEUezP0KGrtt+v0QTrQn9mNT0GYQMP1N12aXYbASix1btiTejFyKvX/Ied0Q==") /* 假钥匙，只用来测试 */ }; Log.add("测试出错", RuntimeException("某个错误")); c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); c.onNodeWithText("上传").performScrollTo(); shot("73-log"); tap("上传"); wait("只在你点“上传”时才传"); assertEquals("", got)
            c.onAllNodesWithText("上传").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); wait("日志已经交给开发者"); assertTrue(got, got.startsWith("PUT /repos/serven918/dm-logs/contents/logs/android-files/")); val body = String(java.util.Base64.getDecoder().decode(org.json.JSONObject(got.substringAfter(".txt ")).getString("content"))); assertTrue(body.contains("某个错误") && body.contains(BuildConfig.VERSION_NAME)); tap("知道了")
            code = 401; tap("上传"); wait("过期"); tap("知道了"); got = ""; v.logKey = { null }; tap("上传"); wait("没有带日志仓库"); assertEquals("", got) } finally { s.stop(); com.dm.core.LogUpload.api = "https://api.github.com" } }
}
