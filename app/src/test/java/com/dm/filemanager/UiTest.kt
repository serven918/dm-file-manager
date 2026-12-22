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
    @Before fun up() {
        r = tmp.newFolder("sd").canonicalFile
        fun f(p: String, n: Int = 2000) = File(r, p).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(n) { (it * 7).toByte() }) }
        listOf("Download/报告.pdf", "Download/合同.docx", "Download/安装包.apk", "DCIM/IMG_01.jpg", "DCIM/VID_02.mp4", "Music/歌.mp3").forEachIndexed { i, x -> f(x, 40000 * (i * i + 1)) }
        File(r, "Documents").mkdir(); File(r, "笔记.txt").writeText("第一行\n第二行 hello"); f("照片备份.jpg", 40000 * 10)
        Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3A7CA5.toInt()) }.let { b -> File(r, "海边.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        Roots.list = listOf(r); Archives.create(listOf(File(r, "笔记.txt"), File(r, "DCIM")), File(r, "资料.zip"), null, Progress())
        MainVM.testRoots = listOf("内部存储" to r); sc = ActivityScenario.launch(MainActivity::class.java)
    }
    @After fun down() { sc.close(); MainVM.testRoots = null; Pc.url = null }
    var dumping = false
    /** 界面静止时，一秒内的重组次数应该接近 0；不断增长说明有死循环 */
    fun probe(n: String) { fun k() = androidx.compose.runtime.Recomposer.runningRecomposers.value.map { "${it.state}:${it.changeCount}" }
        val a = k(); c.mainClock.autoAdvance = false; repeat(60) { c.mainClock.advanceTimeByFrame(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }; println("PROBE $n $a -> ${k()}"); c.mainClock.autoAdvance = true }
    fun shot(n: String) { until { true }; Thread.sleep(300); until { true }; val d = File("build/shots").apply { mkdirs() }
        var v: android.view.View? = null; sc.onActivity { v = it.window.decorView }; val b = Bitmap.createBitmap(v!!.width, v!!.height, Bitmap.Config.ARGB_8888); c.runOnUiThread { v!!.draw(android.graphics.Canvas(b)) }
        File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    fun until(f: () -> Boolean) { val end = System.currentTimeMillis() + 15000; while (true) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); try { c.waitForIdle() } catch (e: Exception) { probe("hang"); throw e }; if (f()) return; if (System.currentTimeMillis() > end) { if (!dumping) { dumping = true; shot("fail-" + Throwable().stackTrace.first { x -> x.methodName in setOf("files", "tools", "viewers", "search", "more") }.methodName) }; fail("等待超时") }; Thread.sleep(30) } }
    fun wait(t: String) = until { c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    fun gone(t: String) = until { c.onAllNodesWithText(t).fetchSemanticsNodes().isEmpty() }
    fun tap(t: String) { wait(t); c.onAllNodesWithText(t)[0].performClick() }
    fun back() = c.onNodeWithContentDescription("返回").performClick()
    fun tool(t: String) { c.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(t)); tap(t) }

    @Test fun files() {
        wait("内部存储"); shot("01-home"); tap("内部存储"); wait("笔记.txt"); shot("02-list")
        c.onNodeWithText("笔记.txt").performTouchInput { longClick() }; wait("已选 1 项"); shot("03-select")
        tap("删除"); wait("放进回收站"); c.onAllNodesWithText("删除").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); gone("笔记.txt"); assertFalse(File(r, "笔记.txt").exists()); assertEquals(1, Trash.list().size)
        // 复制到另一个文件夹
        c.onNodeWithText("海边.png").performTouchInput { longClick() }; tap("复制"); tap("Documents"); wait("这个文件夹是空的"); tap("粘贴"); wait("海边.png"); assertTrue(File(r, "Documents/海边.png").exists())
        // 新建文件夹
        c.onNodeWithContentDescription("更多").performClick(); tap("新建文件夹"); sc.onActivity { it.onBackPressedDispatcher }; probe("dialog"); tap("取消"); File(r, "Documents/新的").mkdir(); c.onNodeWithContentDescription("更多").performClick(); tap("刷新"); wait("新的"); assertTrue(File(r, "Documents/新的").isDirectory)
        c.onNodeWithContentDescription("更多").performClick(); tap("新建标签页"); c.onNodeWithContentDescription("更多").performClick(); tap("双栏显示"); wait("Download"); shot("04-dual")
        c.onNodeWithContentDescription("更多").performClick(); tap("关闭双栏"); c.onNodeWithContentDescription("更多").performClick(); tap("网格显示"); tap("内部存储"); wait("Music"); shot("05-grid")
    }
    @Test fun tools() {
        tool("回收站"); wait("回收站是空的"); back(); tool("空间分析"); wait("最大的文件"); shot("06-space"); back(); tool("垃圾清理"); wait("安装包"); shot("07-junk"); back()
        tool("重复文件"); wait("2 份相同"); shot("15-dup"); back(); tool("应用管理"); wait("DM备份"); back(); tool("电脑连接"); wait("开启"); shot("08-pc-off")
        c.runOnUiThread { Pc.pin = "482915"; Pc.url = "http://192.168.1.23:8080" }; shot("09-pc-on"); back()
    }
    @Test fun viewers() {
        tap("内部存储"); tap("笔记.txt"); wait("第一行"); c.onNode(hasSetTextAction()).performTextInput("加一句 "); tap("保存"); until { File(r, "笔记.txt").readText().contains("加一句") }; shot("10-text"); tap("返回")
        tap("资料.zip"); wait("全部解压"); shot("11-zip"); tap("DCIM"); wait("IMG_01.jpg"); tap("全部解压"); until { File(r, "资料/DCIM/IMG_01.jpg").exists() }
        repeat(2) { c.runOnUiThread { sc.onActivity { it.onBackPressedDispatcher.onBackPressed() } }; until { true } }; tap("海边.png"); shot("12-image")
    }
    @Test fun search() { c.onNodeWithContentDescription("搜索").performClick(); c.onAllNodes(hasSetTextAction())[0].performTextInput("IMG"); c.onNode(hasText("搜索") and hasClickAction()).performClick(); wait("IMG_01.jpg"); shot("13-search") }
    @Test @Config(qualifiers = "+night") fun dark() { wait("内部存储"); shot("14-dark") }
    @Test fun more() { c.onNodeWithContentDescription("我的软件").performClick(); wait("DM browser"); shot("16-apps"); back(); c.onNodeWithContentDescription("关于").performClick(); wait("开发者"); shot("17-about")
        for (t in listOf("版本更新内容" to "第一个版本", "使用说明" to "基本操作", "隐私政策" to "会联网的情况", "客服中心" to "联系方式")) { c.onNodeWithText(t.first).performScrollTo().performClick(); wait(t.second); if (t.first == "使用说明") shot("18-help"); back() } }
}
