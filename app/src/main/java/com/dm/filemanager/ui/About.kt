package com.dm.filemanager.ui

import android.content.*
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.dm.filemanager.*
import com.dm.filemanager.R
import com.dm.filemanager.core.*
import java.io.File

private const val QQ = "153666612"
fun web(c: Context, u: String, vm: MainVM) = try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { vm.message = "没有找到浏览器" }

@Composable fun AppIcon(s: Dp) = Box(Modifier.size(s).clip(RoundedCornerShape(s * 0.24f)).background(Color(0xFF0E5A47)), Alignment.Center) { Image(painterResource(R.drawable.ic_fg), null, Modifier.requiredSize(s * 1.5f)) }
@Composable private fun Card(c: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer), content = c)
@Composable private fun Line(t: String, sub: String? = null, color: Color = Color.Unspecified, btn: Pair<String, () -> Unit>? = null, f: (() -> Unit)? = null) =
    Row((if (f != null) Modifier.clickable(onClick = f) else Modifier).fillMaxWidth().heightIn(min = 54.dp).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(t, color = color); if (sub != null) Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (btn != null) FilledTonalButton(btn.second, Modifier.padding(start = 10.dp), contentPadding = PaddingValues(16.dp, 0.dp)) { Text(btn.first) }
        else if (f != null) Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable fun AboutPage(vm: MainVM) {
    val c = LocalContext.current; val v = BuildConfig.VERSION_NAME; val up = vm.update; var taps by remember { mutableIntStateOf(0) }; var last by remember { mutableLongStateOf(0L) }; var pin by remember { mutableStateOf<String?>(null) }; var bad by remember { mutableStateOf<String?>(null) }
    pin?.let { p -> PinBox(p, bad, { x -> pin = x; bad = null; if (x.length == 4) { bad = vm.tryGate(x); pin = if (bad == null) null else ""; if (pin == null) vm.message = "已显示“接收测试版更新”" } }) { pin = null } }
    Page("关于 DM文件管理器", vm) { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 40.dp).navigationBarsPadding()) {
        Card {
            Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current)).padding(18.dp, 20.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(60.dp)
                Column(Modifier.padding(start = 14.dp)) { Text("DM文件管理器 v$v", Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { if (!vm.gateShown) { val n = System.currentTimeMillis(); taps = if (n - last < 1500) taps + 1 else 1; last = n; if (taps >= 7) { taps = 0; bad = null; pin = "" } } }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White); Text("文件管理 + 快传 + 电脑连接", fontSize = 13.sp, color = Color(0xE6FFFFFF)) } }
            Column(Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp).fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)).padding(14.dp, 10.dp)) {
                listOf("开发者" to "Serven918 · 姜Sir(阿泽汐)", "赞助" to "马克萝卜FPV").forEach { (a, b) -> Row(Modifier.padding(vertical = 3.dp)) { Text(a, Modifier.width(62.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(b, fontWeight = FontWeight.SemiBold) } } }
            Line("检查更新", vm.updateText, btn = (if (up != null) "下载新版" else "检查更新") to { if (up != null) web(c, up.url, vm) else vm.checkUpdate() })
            if (vm.gateShown) Row(Modifier.padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("接收测试版更新"); Text("先收到新功能，可能不稳定", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Switch(vm.betaOn, vm::switchBeta) }
            up?.notes?.forEach { n -> Text("${n.version}\n" + n.items.joinToString("\n") { "· $it" }, Modifier.padding(16.dp, 0.dp, 16.dp, 10.dp), fontSize = 13.sp, lineHeight = 20.sp) }
            Button({ c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "DM文件管理器：管理手机文件、压缩包，还能在电脑浏览器里管理手机。\n下载：${Update.page(Update.REPO)}"), "分享")) }, Modifier.fillMaxWidth().padding(16.dp, 6.dp, 16.dp, 16.dp).height(48.dp)) { Text("分享给朋友（微信、QQ 等）") }
        }
        Head("风格"); Card { Row(Modifier.padding(10.dp, 12.dp)) { STYLES.forEach { (k, n) -> val on = vm.style == k
            val g = when (k) { "default" -> listOf(Color.White, Color(0xFFE3E8F0)); "dark" -> listOf(Color(0xFF3A3F47), Color(0xFF0F1114)); "green" -> listOf(Color(0xFF4ADE80), Color(0xFF16A34A)); else -> listOf(Color.White, Color.White, Color(0xFF14161A), Color(0xFF14161A)) }
            Column(Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(16.dp)).then(if (on) Modifier.background(MaterialTheme.colorScheme.secondaryContainer).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier).clickable { vm.pickStyle(k) }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (k == "auto") androidx.compose.ui.graphics.Brush.linearGradient(0f to g[0], 0.5f to g[1], 0.5f to g[2], 1f to g[3]) else androidx.compose.ui.graphics.Brush.linearGradient(g)).border(1.dp, Color(0x40808080), CircleShape), Alignment.Center) { if (on) Icon(IcCheck, "正在用", Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                Text(n, Modifier.padding(top = 8.dp), fontSize = 13.sp, maxLines = 1, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) } } } }
        Head("帮助与反馈"); Card {
            Line("版本更新内容", "每个版本改了什么") { vm.push(Screen.Help("更新内容")) }
            Line("使用说明", "每个功能怎么用") { vm.push(Screen.Help("使用说明")) }
            Line("日志", "出了问题点“导出”，再发给作者查原因。里面有手机型号和出错信息，可能包含文件名。", btn = "导出" to {
                val f = File(c.cacheDir, "DM文件管理器日志.txt"); f.writeText("DM文件管理器 v$v · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n\n" + Log.text().ifEmpty { "没有出错记录" }); share(c, listOf(f), vm) })
            Line("QQ群", QQ, btn = "复制" to { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("QQ群", QQ)); vm.message = "已复制 QQ群号 $QQ" })
        }
        Head("协议与隐私"); Card { listOf("用户协议", "隐私政策", "侵权投诉指引", "客服中心").forEach { p -> Line(p, if (p == "隐私政策") "不收集、不上传你的任何文件" else null) { vm.push(Screen.Help(p)) } } }
        Head("卸载"); Card { @Suppress("DEPRECATION") Line("卸载 DM文件管理器", "手机里的文件不会被删除。回收站里的文件会留在存储里，建议先清空。", MaterialTheme.colorScheme.error) { c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${c.packageName}"))) } }
    } }
}

/** 输 4 位数字：自带键盘，输满自动确认 */
@Composable private fun PinBox(v: String, err: String?, set: (String) -> Unit, close: () -> Unit) = androidx.compose.ui.window.Dialog(close) { PinPad(v, err, set, close) }
@Composable fun PinPad(v: String, err: String?, set: (String) -> Unit, close: () -> Unit) = Column(Modifier.width(312.dp).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(22.dp, 26.dp, 22.dp, 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(62.dp).background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current), RoundedCornerShape(20.dp)), Alignment.Center) { Icon(IcLock, null, Modifier.size(30.dp), tint = Color.White) }
    Text("请输入密码", Modifier.padding(top = 14.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text(err ?: "4 位数字，输满自动确认", Modifier.padding(top = 4.dp), fontSize = 13.sp, color = if (err != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(4) { k -> val on = k < v.length; Box(Modifier.size(46.dp, 52.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(14.dp)).then(if (err != null || k == v.length) Modifier.border(2.dp, if (err != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)) else Modifier), Alignment.Center) { if (on) Box(Modifier.size(13.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape)) } } }
    listOf("123", "456", "789", "x0<").forEach { r -> Row { r.forEach { k -> Box(Modifier.weight(1f).height(54.dp).padding(4.dp).clip(RoundedCornerShape(16.dp)).then(if (k.isDigit()) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)) else Modifier).clickable { when (k) { 'x' -> close(); '<' -> set(v.dropLast(1)); else -> if (v.length < 4) set(v + k) } }, Alignment.Center) {
        Text(when (k) { 'x' -> "取消"; '<' -> "删除"; else -> k.toString() }, fontSize = if (k.isDigit()) 22.sp else 15.sp, fontWeight = if (k.isDigit()) FontWeight.Medium else FontWeight.Normal, color = if (k.isDigit()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) } } } }
}

private class Soft(val icon: Int, val name: String, val on: String, val about: String, val prefix: String, val ext: String)
private val SOFTS = listOf(
    Soft(R.drawable.app_download, "DM download", "手机", "下载器：多线程下载、断点续传、静音模式、m3u8", "DM-download-", "apk"),
    Soft(R.drawable.app_browser, "DM browser", "手机", "浏览器：网页视频检测、一键下载、广告拦截、整页翻译", "DM-browser-", "apk"),
    Soft(R.drawable.app_player, "DM player", "手机", "播放器：连续剧自动归组、看过记录、隐藏视频、快传", "DM-player-", "apk"),
    Soft(R.drawable.app_pc_dm, "DM download", "电脑", "多线程下载：网页视频一键下载、断点续传、浏览器扩展", "DM-Setup-", "exe"),
    Soft(R.drawable.app_pc_player, "DM player", "电脑", "视频播放器 + 浏览器：常见格式都能放", "DM-player-Setup-", "exe"))

@Composable fun MyAppsPage(vm: MainVM) {
    val c = LocalContext.current
    Page("我的软件", vm) { LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("都是 serven918 开发的，免费无广告。点一下就下载最新版。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { AppCard({ AppIcon(46.dp) }, "DM文件管理器", "正在用", "文件管理、压缩包、清理、电脑连接", true, null) }
        items(SOFTS) { s -> AppCard({ Image(painterResource(s.icon), null, Modifier.size(46.dp)) }, s.name, s.on, s.about, false) {
            vm.run("正在查找 ${s.name} 最新版", done = { u: String -> web(c, u, vm) }) { runCatching { Update.latest(Update.DM_REPO, s.prefix, s.ext) }.getOrNull() ?: Update.page(Update.DM_REPO) } } }
    } }
}
@Composable private fun AppCard(icon: @Composable () -> Unit, n: String, tag: String, d: String, me: Boolean, f: (() -> Unit)?) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
    .background(if (me) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer).then(if (f != null) Modifier.clickable(onClick = f) else Modifier).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    icon(); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(n, fontWeight = FontWeight.SemiBold); Text(tag, Modifier.padding(start = 8.dp).background(if (me) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(8.dp, 1.dp), fontSize = 11.sp, color = if (me) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(d, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (f != null) Text("下载", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

@Composable fun HelpPage(vm: MainVM, page: String) {
    val c = LocalContext.current
    val t = remember(page) { if (page == "更新内容") c.assets.open("CHANGELOG.md").bufferedReader().readText().substringAfter("\n") else c.assets.open("help.md").bufferedReader().readText().substringAfter("# $page\n").substringBefore("\n# ") }
    Page(page, vm) { LazyColumn(contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 40.dp)) { items(t.trim().lines()) { l -> when {
        l.startsWith("## ") -> Text(l.drop(3), Modifier.padding(top = 16.dp, bottom = 4.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        l.startsWith("- ") -> Row(Modifier.padding(vertical = 3.dp)) { Text("·  "); Text(l.drop(2), lineHeight = 23.sp) }
        l.isNotBlank() -> Text(l, Modifier.padding(vertical = 4.dp), lineHeight = 24.sp) } } } }
}
