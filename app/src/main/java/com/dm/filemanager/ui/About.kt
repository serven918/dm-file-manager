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

@Composable fun AppIcon(s: Dp) = Image(painterResource(R.drawable.app_icon), null, Modifier.size(s))
@Composable private fun Card(c: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer), content = c)
@Composable private fun Line(t: String, sub: String? = null, color: Color = Color.Unspecified, btn: Pair<String, () -> Unit>? = null, f: (() -> Unit)? = null) =
    Row((if (f != null) Modifier.clickable(onClick = f) else Modifier).fillMaxWidth().heightIn(min = 54.dp).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(t, color = color); if (sub != null) Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (btn != null) FilledTonalButton(btn.second, Modifier.padding(start = 10.dp), contentPadding = PaddingValues(16.dp, 0.dp)) { Text(btn.first) }
        else if (f != null) Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable fun AboutPage(vm: MainVM) {
    val c = LocalContext.current; val v = BuildConfig.VERSION_NAME; var taps by remember { mutableIntStateOf(0) }; var last by remember { mutableLongStateOf(0L) }; var pin by remember { mutableStateOf<String?>(null) }; var bad by remember { mutableStateOf<String?>(null) }
    pin?.let { p -> PinBox(p, bad, { x -> pin = x; bad = null; if (x.length == 4) { bad = vm.tryGate(x); pin = if (bad == null) null else ""; if (pin == null) vm.message = "已显示“接收测试版更新”" } }) { pin = null } }
    var askLog by remember { mutableStateOf(false) }
    if (askLog) Ask("上传日志", "日志会交给开发者，用来查出问题在哪里。\n日志里有手机型号、软件设置和出错信息，可能包含文件名，没有密码，也没有你的文件。\n只在你点“上传”时才传。", "上传", onNo = { askLog = false }) { vm.uploadLog() }
    vm.logDone?.let { (ok, t) -> AlertDialog({ vm.logDone = null }, title = { Text(if (ok) "上传好了" else "没有上传", fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = { Text(t, lineHeight = 22.sp) }, confirmButton = { TextButton({ vm.logDone = null }) { Text("知道了") } }) }
    Page("关于 DM文件管理器", vm) { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 40.dp).navigationBarsPadding()) {
        Card {
            Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current)).padding(18.dp, 20.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(60.dp)
                Column(Modifier.padding(start = 14.dp)) { Text("DM文件管理器 v$v", Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { if (!vm.gateShown) { val n = System.currentTimeMillis(); taps = if (n - last < 1500) taps + 1 else 1; last = n; if (taps >= 7) { taps = 0; bad = null; pin = "" } } }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White); Text("文件管理 + 快传 + 电脑连接", fontSize = 13.sp, color = Color(0xE6FFFFFF)) } }
            // 开发者、赞助：和 DM 一样单独一块，写得明显
            val a = if (LocalDark.current) 0.2f else 0.12f; val sh = RoundedCornerShape(16.dp)
            Column(Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF6366F1).copy(alpha = a), Color(0xFFEC4899).copy(alpha = a))), sh).border(1.dp, Color(0x406366F1), sh).padding(12.dp, 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(Triple("开发者", "Serven918 · 姜Sir(阿泽汐)", listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))), Triple("赞助", "马克萝卜FPV", listOf(Color(0xFFF59E0B), Color(0xFFEC4899)))).forEach { (l, n, g) -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(l, Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(g), RoundedCornerShape(10.dp)).padding(10.dp, 3.dp), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text(n, Modifier.padding(start = 9.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold) } } }
            UpdateBox(vm)
            Row(Modifier.fillMaxWidth().clickable { vm.switchAuto(!vm.autoUp) }.padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("自动更新"); Text("打开软件时弹窗提示；连着 Wi-Fi 会自动下载，点一下就安装", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Switch(vm.autoUp, vm::switchAuto) }
            if (vm.gateShown) Row(Modifier.padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("接收测试版更新"); Text("先收到新功能，可能不稳定", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Switch(vm.betaOn, vm::switchBeta) }
            Button({ c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "DM文件管理器：管理手机文件、压缩包，还能在电脑浏览器里管理手机。\n下载：${Update.page(Update.REPO)}"), "分享")) }, Modifier.fillMaxWidth().padding(16.dp, 6.dp, 16.dp, 16.dp).height(48.dp)) { Text("分享给朋友（微信、QQ 等）") }
        }
        Head("风格"); Card { Row(Modifier.padding(10.dp, 12.dp)) { STYLES.forEach { (k, n) -> val on = vm.style == k
            val g = when (k) { "default" -> listOf(Color.White, Color(0xFFE3E8F0)); "dark" -> listOf(Color(0xFF3A3F47), Color(0xFF0F1114)); "green" -> listOf(Color(0xFF4ADE80), Color(0xFF16A34A)); else -> listOf(Color.White, Color.White, Color(0xFF14161A), Color(0xFF14161A)) }
            Column(Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(16.dp)).then(if (on) Modifier.background(MaterialTheme.colorScheme.secondaryContainer).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier).clickable { vm.pickStyle(k) }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (k == "auto") androidx.compose.ui.graphics.Brush.linearGradient(0f to g[0], 0.5f to g[1], 0.5f to g[2], 1f to g[3]) else androidx.compose.ui.graphics.Brush.linearGradient(g)).border(1.dp, Color(0x40808080), CircleShape), Alignment.Center) { if (on) Icon(IcCheck, "正在用", Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                Text(n, Modifier.padding(top = 8.dp), fontSize = 13.sp, maxLines = 1, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) } } } }
        Head("帮助与反馈"); Card {
            Line("版本更新内容", "每个版本改了什么") { vm.push(Screen.Help("更新内容")) }
            Line("备份 / 恢复设置", "换手机、重装前先备份") { vm.push(Screen.Settings) }
            Line("使用说明", "每个功能怎么用") { vm.push(Screen.Help("使用说明")) }
            Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 10.dp)) { Text("日志"); Text("出了问题点“上传”，把日志交给作者查原因（点了才传，没有密码）", fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("自己导出", Modifier.clip(RoundedCornerShape(8.dp)).clickable { val f = File(c.cacheDir, "DM文件管理器日志.txt"); f.writeText(vm.logText()); share(c, listOf(f), vm) }.padding(vertical = 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
                Button({ if (vm.logAgreed) vm.uploadLog() else askLog = true }, contentPadding = PaddingValues(18.dp, 0.dp)) { Text("上传") } }
            Line("QQ群", QQ, btn = "复制" to { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("QQ群", QQ)); vm.message = "已复制 QQ群号 $QQ" })
        }
        Head("协议与隐私"); Card { listOf("用户协议", "隐私政策", "侵权投诉指引", "客服中心").forEach { p -> Line(p, if (p == "隐私政策") "不收集、不上传你的任何文件" else null) { vm.push(Screen.Help(p)) } } }
        Head("卸载"); Card { @Suppress("DEPRECATION") Line("卸载 DM文件管理器", "手机里的文件不会被删除。回收站里的文件会留在存储里，建议先清空。", MaterialTheme.colorScheme.error) { c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${c.packageName}"))) } }
    } }
}

/** 关于页里的更新状态：一个按钮走完检查、下载、安装 */
@Composable private fun UpdateBox(vm: MainVM) { val c = LocalContext.current; val x = vm.update; val hot = x != null
    Column(Modifier.padding(16.dp, 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (hot) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)).padding(16.dp, 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current), CircleShape), Alignment.Center) { if (vm.up == Up.CHECKING) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp) else Icon(if (hot) IcDown else IcCheck, null, Modifier.size(22.dp), tint = Color.White) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(when (vm.up) { Up.CHECKING -> "正在检查…"; Up.LATEST -> "已经是最新版"; Up.FAIL -> "没有查到"; Up.LOADING -> "正在下载 ${x?.latest}"; Up.READY -> "${x?.latest} 已下载好"; Up.FOUND, Up.BROKEN -> "有新版本 ${x?.latest}"; Up.IDLE -> "检查更新" }, fontWeight = FontWeight.SemiBold)
                Text(when (vm.up) { Up.FAIL -> "请检查网络后再试"; Up.LOADING -> "${(vm.upPart * 100).toInt()}%"; Up.READY -> "点“安装”就更新，文件和设置都保留"; Up.BROKEN -> "下载中断了，再试一次"; else -> "现在是 ${BuildConfig.VERSION_NAME}" }, fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (vm.up != Up.CHECKING && vm.up != Up.LOADING) Button({ when (vm.up) { Up.READY -> vm.install(c); Up.FOUND, Up.BROKEN -> vm.download(); else -> vm.checkUpdate() } }, contentPadding = PaddingValues(18.dp, 0.dp)) { Text(when (vm.up) { Up.READY -> "安装"; Up.FOUND -> "下载"; Up.BROKEN -> "重试"; else -> "检查" }) } }
        if (vm.up == Up.LOADING) LinearProgressIndicator({ vm.upPart }, Modifier.padding(top = 12.dp).fillMaxWidth().height(8.dp), gapSize = 0.dp, drawStopIndicator = {})
        x?.notes?.forEach { n -> Text(n.version, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp); n.items.forEach { Text("· $it", fontSize = 13.sp, lineHeight = 20.sp) } }
        if (vm.up == Up.BROKEN && x != null) TextButton({ web(c, x.url, vm) }, contentPadding = PaddingValues(0.dp)) { Text("改用浏览器下载") }
    } }
/** 发现新版时弹出，不管在哪个页面 */
@Composable fun UpdateDialog(vm: MainVM) { val x = vm.update ?: return; if (!vm.askUp) return; val c = LocalContext.current; val load = vm.up == Up.LOADING
    AlertDialog(onDismissRequest = {}, icon = { Circle(IcDown, MaterialTheme.colorScheme.primary, 58.dp) }, title = { Text("新版本 ${x.latest}") }, text = { Column(Modifier.fillMaxWidth()) {
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) { x.notes.forEach { n -> if (x.notes.size > 1) Text(n.version, Modifier.padding(top = 6.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp); n.items.forEach { Text("· $it", fontSize = 14.sp, lineHeight = 22.sp) } } }
        if (load) { LinearProgressIndicator({ vm.upPart }, Modifier.padding(top = 16.dp).fillMaxWidth().height(8.dp), gapSize = 0.dp, drawStopIndicator = {}); Text("正在下载 ${(vm.upPart * 100).toInt()}%", Modifier.padding(top = 6.dp), fontSize = 13.sp) }
        if (vm.up == Up.BROKEN) Text("下载中断了，请再试一次", Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error, fontSize = 13.sp) } },
        confirmButton = { if (!load) Button({ if (vm.up == Up.READY) { vm.askUp = false; vm.install(c) } else vm.download() }) { Text(if (vm.up == Up.READY) "立即安装" else if (vm.up == Up.BROKEN) "重试" else "下载并安装") } }, dismissButton = { Row { TextButton({ vm.later() }) { Text("以后再说") }; if (load) TextButton({ vm.askUp = false }) { Text("后台下载") } } }) }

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

private class Soft(val icon: Int, val name: String, val on: String, val about: String, val prefix: String, val ext: String, val repo: String = Update.DM_REPO, val dir: String = "release")
private val SOFTS = listOf(
    Soft(R.drawable.app_download, "DM download", "手机", "下载器：多线程下载、断点续传、静音模式、m3u8", "DM-download-", "apk"),
    Soft(R.drawable.app_browser, "DM browser", "手机", "浏览器：网页视频检测、一键下载、广告拦截、整页翻译", "DM-browser-", "apk"),
    Soft(R.drawable.app_player, "DM player", "手机", "播放器：连续剧自动归组、看过记录、隐藏视频、快传", "DM-player-", "apk"),
    Soft(R.drawable.app_pc_dm, "DM download", "电脑", "多线程下载：网页视频一键下载、断点续传、浏览器扩展", "DM-Setup-", "exe"),
    Soft(R.drawable.app_pc_player, "DM player", "电脑", "视频播放器 + 浏览器：常见格式都能放", "DM-player-Setup-", "exe"),
    Soft(R.drawable.app_call, "DM通话记录文案", "手机", "通话录音自动识别成文字，其他语言翻译成中文，中文翻译成韩文", "CallTranscript-v", "apk", "serven918/call-recording-copy", "apk"))

@Composable fun MyAppsPage(vm: MainVM) {
    val c = LocalContext.current
    Page("我的软件", vm) { LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("都是 serven918 开发的，免费无广告。点一下就下载最新版。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // 正在用的在最上面，通话记录在最下面（用户要求）
        item { AppCard({ AppIcon(46.dp) }, "DM文件管理器", "正在用", "文件管理、私密文件夹、清理、照片备份、电脑连接", true, null) }
        items(SOFTS) { s -> AppCard({ Image(painterResource(s.icon), null, Modifier.size(46.dp)) }, s.name, s.on, s.about, false) {
            vm.run("正在查找 ${s.name} 最新版", done = { u: String -> web(c, u, vm) }) { runCatching { Update.latest(s.repo, s.prefix, s.ext, s.dir) }.getOrNull() ?: Update.page(s.repo, s.dir) } } }
    } }
}
@Composable private fun AppCard(icon: @Composable () -> Unit, n: String, tag: String, d: String, me: Boolean, f: (() -> Unit)?) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
    .background(MaterialTheme.colorScheme.surfaceContainer).then(if (me) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp)) else Modifier).then(if (f != null) Modifier.clickable(onClick = f) else Modifier).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    icon(); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(n, fontWeight = FontWeight.SemiBold); Text(tag, Modifier.padding(start = 8.dp).background(if (me) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(8.dp, 1.dp), fontSize = 11.sp, color = if (me) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(d, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (f != null) Text("下载", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

@Composable fun HelpPage(vm: MainVM, page: String) {
    val c = LocalContext.current
    val t = remember(page) { if (page == "更新内容") c.assets.open("CHANGELOG.md").bufferedReader().readText().substringAfter("\n") else c.assets.open("help.md").bufferedReader().readText().substringAfter("# $page\n").substringBefore("\n# ") }
    // 每个小标题一张卡片
    val parts = remember(t) { val out = ArrayList<Pair<String, ArrayList<String>>>(); t.trim().lines().filter { it.isNotBlank() }.forEach { l -> if (l.startsWith("## ")) out += l.drop(3) to ArrayList() else { if (out.isEmpty()) out += "" to ArrayList(); out.last().second += l } }; out }
    Page(page, vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(parts) { (h, ls) -> Card { Column(Modifier.padding(18.dp, 15.dp)) {
        if (h.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { val m = Regex("^(\\d+\\.\\d+\\.\\d+)[（(](.*)[）)]").find(h)
            if (m != null) { Text(m.groupValues[1], Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(9.dp)).padding(10.dp, 3.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text(m.groupValues[2], Modifier.padding(start = 10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); if (m.groupValues[1] == BuildConfig.VERSION_NAME) Text("正在用", Modifier.padding(start = 10.dp), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.primary) }
            else Text(h, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
        ls.forEach { l -> if (l.startsWith("- ")) Row(Modifier.padding(vertical = 4.dp)) { Box(Modifier.padding(top = 9.dp).size(5.dp).background(MaterialTheme.colorScheme.primary, CircleShape)); Text(l.drop(2), Modifier.padding(start = 11.dp), fontSize = 14.5.sp, lineHeight = 22.sp) } else Text(l, Modifier.padding(vertical = 3.dp), fontSize = 14.5.sp, lineHeight = 23.sp) }
    } } } } }
}
