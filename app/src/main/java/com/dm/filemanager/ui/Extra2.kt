package com.dm.filemanager.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Quick
import kotlinx.coroutines.*
import java.io.File
import java.util.Date

fun taskName(t: String) = when (t) { "pdf" -> "选要合成的图片"; "video" -> "选要压缩的视频"; else -> "选要压缩的图片" }
@Composable private fun Bottom(c: @Composable RowScope.() -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, content = c) }
@Composable fun TaskBar(vm: MainVM, task: String, files: List<File>, clear: () -> Unit) { var ask by remember { mutableStateOf(false) }; val l = files.toList()
    Bottom { Text(if (task == "pdf") "按点选的顺序排页" else size(l.sumOf { it.length() }), Modifier.weight(1f), fontSize = 14.sp); Button({ if (task == "pdf") vm.makePdf(l, clear) else ask = true }) { Text(if (task == "pdf") "合成 PDF（${l.size} 张）" else "压缩 ${l.size} 个") } }
    if (ask) Smaller(vm, l, { ask = false }, clear) }
@Composable fun Smaller(vm: MainVM, files: List<File>, close: () -> Unit, done: () -> Unit) { var lv by remember { mutableStateOf(Kit.Level.MID) }; var swap by remember { mutableStateOf(false) }; val video = files.any { Kind.of(it.name) == Kind.VIDEO }
    AlertDialog(close, title = { Text("压缩 ${files.size} 个${if (video) "视频" else "图片"}", fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = { Column {
        Kit.Level.entries.forEach { l -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { lv = l }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(lv == l, { lv = l }); Column { Text(l.label, fontSize = 16.sp); Text(l.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).clickable { swap = !swap }, verticalAlignment = Alignment.CenterVertically) { Checkbox(swap, { swap = it }); Text("压缩后把原来的放进回收站", fontSize = 14.5.sp) }
        Text(if (video) "新文件放在原来的旁边。视频要压一会儿，请不要离开这个软件。" else "新文件放在原来的旁边，名字后面有“_压缩”。", Modifier.padding(top = 6.dp), fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        confirmButton = { Button({ close(); vm.shrink(files, lv, swap, done) }) { Text("开始压缩") } }, dismissButton = { TextButton(close) { Text("取消") } }) }
@Composable private fun Big(i: ImageVector, col: Color, t: String, s: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = f).padding(18.dp, 18.dp), verticalAlignment = Alignment.CenterVertically) { Circle(i, col, 50.dp)
    Column(Modifier.padding(start = 16.dp).weight(1f)) { Text(t, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold); Text(s, Modifier.padding(top = 3.dp), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable fun KitPage(vm: MainVM) { val c = LocalContext.current; Page("图片工具", vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item { Big(IcDoc, Color(0xFFD08A1D), "图片合成 PDF", "几张图片变成一个 PDF，一张一页") { vm.push(Screen.Find(Kind.IMAGE, null, "pdf")) } }
    item { Big(IcImage, Color(0xFFE0457B), "把图片压小", "发送更快，也省空间") { vm.push(Screen.Find(Kind.IMAGE, null, "image")) } }
    item { Big(IcVideo, Color(0xFF9A4BD6), "把视频压小", "视频大的话要等一会儿") { vm.push(Screen.Find(Kind.VIDEO, null, "video")) } }
    item { Big(IcGrid, Color(0xFF2E86C9), "添加桌面快捷按钮", "在桌面一点就打开图片、下载、快传、照片清理") { if (!Widget.pin(c)) vm.message = "长按桌面空白处，点“小组件”，找到 DM文件管理器 添加" } } } } }

@Composable fun BackupPage(vm: MainVM) { val c = LocalContext.current; val v = Backup.version; val t = remember(v) { Backup.target(c) }; val auto = remember(v) { Backup.auto(c) }; val all = remember(v) { Backup.all(c) }; var pick by remember { mutableStateOf(false) }; val main = vm.roots[0].second
    val left by scan(v, t?.id, all) { p -> Backup.pending(c, main, p) }; val l = left?.getOrNull(); val mute = MaterialTheme.colorScheme.onSurfaceVariant
    val note = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}; var free by remember { mutableStateOf(AutoBackup.free(c)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) free = AutoBackup.free(c) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    Page("照片备份", vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current)).padding(22.dp, 20.dp)) { val w = Color.White
            if (Backup.running) { Text("正在备份", color = w, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text(Backup.text, Modifier.padding(top = 6.dp, bottom = 12.dp), color = Color(0xE6FFFFFF), fontSize = 13.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis); LinearProgressIndicator({ Backup.part }, Modifier.fillMaxWidth(), color = w, trackColor = Color(0x55FFFFFF))
                TextButton({ Backup.stopByHand(c) }, Modifier.padding(top = 6.dp)) { Text("停止", color = w) } }
            else { Text(if (t == null) "还没选备份到哪里" else if (l == null) "正在查找…" else if (l.isEmpty()) "都备份好了" else "还有 ${l.size} 个没备份", color = w, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(if (t == null) "照片视频复制一份到电脑或 U 盘，手机里的不会删" else "备份到：${t.name}" + (if (!l.isNullOrEmpty()) "，共 ${size(l.sumOf { it.length() })}" else "") + (Backup.lastTime(c).let { if (it > 0) "\n上次：" + timeFmt.format(Date(it)) else "" }), Modifier.padding(top = 6.dp), color = Color(0xE6FFFFFF), fontSize = 13.5.sp, lineHeight = 20.sp)
                Button({ if (t == null) pick = true else vm.backupNow() }, Modifier.padding(top = 14.dp).fillMaxWidth().height(48.dp), enabled = t == null || !l.isNullOrEmpty(), colors = ButtonDefaults.buttonColors(containerColor = w, contentColor = LocalGrad.current[1], disabledContainerColor = Color(0x66FFFFFF), disabledContentColor = w)) { Text(if (t == null) "选择备份到哪里" else "现在备份", fontSize = 15.5.sp) } } } }
        Backup.last?.let { s -> if (!Backup.running) item { Text(s, Modifier.padding(horizontal = 14.dp), fontSize = 14.sp, lineHeight = 20.sp) } }
        if (t != null) item { Panel {
            Row(Modifier.fillMaxWidth().clickable(enabled = !Backup.running) { pick = true }.padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("备份到哪里", fontSize = 16.sp); Text(t.name, fontSize = 13.sp, color = mute) }; Text("更换 ›", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp) }
            Row(Modifier.fillMaxWidth().padding(18.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Text("包括所有图片和视频", fontSize = 16.sp); Text(if (all) "截图、下载、聊天图片也备份" else "现在只备份相机拍的", fontSize = 13.sp, color = mute) }; Switch(all, { Backup.all(c, it) }, Modifier.semantics { contentDescription = "包括所有图片和视频" }, enabled = !Backup.running) }
            Row(Modifier.fillMaxWidth().padding(18.dp, 8.dp, 18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Text("自动备份", fontSize = 16.sp); Text(if (t.kind == "usb") "插着 U 盘时自动备份新照片，黑屏、切换窗口也继续" else "连着 Wi-Fi、电脑开着 DM 软件时自动备份新照片，黑屏、切换窗口也继续", fontSize = 13.sp, lineHeight = 18.sp, color = mute) }
                Switch(auto, { vm.switchBackup(it); if (it && android.os.Build.VERSION.SDK_INT >= 33) note.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, Modifier.semantics { contentDescription = "自动备份" }) } } }
        if (t != null && auto) item { Panel { Row(Modifier.padding(18.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) { Circle(if (free) IcCheck else IcPower, if (free) Color(0xFF22A55B) else Color(0xFFE08A1B), 42.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(if (free) "已允许后台运行" else "还差一步：允许后台运行", fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(if (free) "拍完照片几分钟内会自动备份，不用打开软件" else "不允许的话，黑屏后手机可能会让备份停下来", Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 18.sp, color = mute) }
            if (!free) Button({ @android.annotation.SuppressLint("BatteryLife") val i = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.packageName)); runCatching { c.startActivity(i) }.onFailure { runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } } }, contentPadding = PaddingValues(18.dp, 0.dp)) { Text("允许") } } } }
        item { Text("只复制，不会删手机里的照片。" + if (t?.kind == "pc") "\n电脑收到后，放在电脑 DM 软件的快传文件夹里。" else if (t != null) "\nU 盘里放在“DM备份”文件夹，按月份分好。" else "", Modifier.padding(horizontal = 14.dp), fontSize = 13.sp, lineHeight = 20.sp, color = mute) } } }
    if (pick) { LaunchedEffect(Unit) { withContext(Dispatchers.IO) { while (isActive) { runCatching { Quick.scan() }; delay(2500) } } }; val usb = vm.roots.drop(1)
        AlertDialog({ pick = false }, title = { Text("备份到哪里？", fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { fun choose(x: Backup.Target) { Backup.set(c, x); AutoBackup.plan(c); pick = false }
            Text("U 盘、存储卡", fontSize = 13.sp, color = mute); if (usb.isEmpty()) Text("没找到。插上 U 盘后再打开这里。", Modifier.padding(vertical = 10.dp), fontSize = 14.sp)
            usb.forEach { (n, d) -> Pickable(IcCopy, n, "还剩 ${size(d.usableSpace)}") { choose(Backup.Target("usb", d.path, n)) } }
            Text("电脑或另一台手机", Modifier.padding(top = 14.dp), fontSize = 13.sp, color = mute); if (Quick.devices.isEmpty()) Text("正在找…请在电脑上打开 DM 软件，并连同一个 Wi-Fi。", Modifier.padding(vertical = 10.dp), fontSize = 14.sp, lineHeight = 20.sp)
            Quick.devices.forEach { d -> val id = Quick.ids[Quick.key(d)]; fun take() { val x = Quick.ids[Quick.key(d)]; if (x != null) choose(Backup.Target("pc", x, d.name)) }
                Pickable(if (d.kind == "pc") IcPc else IcPhone, d.name, if (Quick.linking == Quick.key(d)) "正在连接…" else if (Quick.known(d)) "已连好，点一下就选它" else "第一次要先连接，点这里") { if (id == null) vm.message = "还没读到设备信息，请再点一次" else if (Quick.known(d)) take() else Quick.connect(d.host, d.port, d.name) { take() } } } } },
            confirmButton = { TextButton({ pick = false }) { Text("取消") } }) } }
@Composable private fun Pickable(i: ImageVector, t: String, s: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)).clickable(onClick = f).padding(12.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary); Column(Modifier.padding(start = 12.dp)) { Text(t, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(s, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }

@Composable fun SettingsPage(vm: MainVM) { val c = LocalContext.current; val open = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) vm.loadSettings(c, u) {} }
    Page("备份 / 恢复设置", vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Big(IcCloud, Color(0xFF2F9E44), "备份设置", "收藏、风格、排序和各种开关，存成一个文件") { vm.saveSettings() } }
        item { Big(IcDown, Color(0xFF2E86C9), "恢复设置", "选之前备份的文件，现在的设置会被换掉") { runCatching { open.launch("*/*") }.onFailure { vm.message = "打不开文件选择" } } }
        item { Text("文件存在“下载/DM备份”。换手机时用快传把它发到新手机，再点“恢复设置”。\n\n私密文件夹、快传配对和照片备份的目标不在里面：私密文件夹请先把文件取出再换手机，快传在新手机上重新连一次就行。", Modifier.padding(horizontal = 14.dp), fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }

@Composable fun LockedCard(vm: MainVM) = Box(Modifier.padding(top = 12.dp)) { Big(IcLock, Color(0xFF3F51B5), "被系统锁住的文件夹", "Android/data 和 obb，要另外装 Shizuku") { vm.push(Screen.Locked(Locked.ROOT, "锁住的文件夹")) } }
@Composable fun LockedPage(vm: MainVM, s: Screen.Locked) { val c = LocalContext.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) Locked.check(c) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    if (Locked.state != Locked.St.READY) { LockedGuide(vm); return }
    val top = s.path == Locked.ROOT; val sel = remember { mutableStateListOf<Locked.Item>() }; var del by remember { mutableStateOf(false) }; val pkgs = s.path == Locked.ROOT + "/data" || s.path == Locked.ROOT + "/obb"
    val r by scan(vm.version, s.path) { p -> if (top) listOf("data", "obb").map { Locked.Item(Locked.ROOT + "/" + it, it, true, 0, 0) to it } else Locked.list(s.path, p).map { i -> i to if (pkgs) runCatching { c.packageManager.getApplicationInfo(i.name, 0).loadLabel(c.packageManager).toString() }.getOrDefault(i.name) else i.name }.let { l -> if (pkgs) l.sortedBy { (it.second == it.first.name).toString() + it.second.lowercase() } else l } }
    BackHandler(sel.isNotEmpty() && LocalTop.current) { sel.clear() }
    Page(if (sel.isEmpty()) s.name else "已选 ${sel.size} 项", vm, bottom = { if (sel.isNotEmpty()) Bottom { Spacer(Modifier.weight(1f)); if (!pkgs) TextButton({ del = true }) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }; Button({ vm.copyLocked(sel.toList(), s.name) { sel.clear() } }) { Text("拷到下载") } } }) { val l = r?.getOrNull()
        when { r == null -> Wait("正在读取…"); l == null -> Empty(r!!.exceptionOrNull()?.message ?: "打不开", IcLock); l.isEmpty() -> Empty("空文件夹")
            else -> LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp)) { items(l.size, key = { l[it].first.path }) { k -> val (i, n) = l[k]; val on = sel.any { it.path == i.path }; fun t() { if (!sel.removeAll { it.path == i.path }) sel += i }
                Row(Modifier.cardRow(k == 0, k == l.lastIndex, on, 72.dp).combinedClickable(onClick = { if (sel.isNotEmpty()) t() else if (i.dir) vm.push(Screen.Locked(i.path, n)) else vm.viewLocked(i) { f -> openFile(c, f, vm) } }, onLongClick = { if (!top) t() }).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i.dir) Image(FolderArt, null, Modifier.size(42.dp)) else { val kd = Kind.of(i.name); val g = kd.glyph(); Box(Modifier.size(42.dp).background(kd.color().copy(alpha = 0.16f), RoundedCornerShape(11.dp)), Alignment.Center) { if (g != null) Icon(g, null, Modifier.size(20.dp), tint = kd.color().tone()) else Text(i.name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "文件" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = kd.color().tone()) } }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(if (top) (if (i.name == "data") "应用数据（data）" else "游戏数据包（obb）") else n, maxLines = 2, overflow = TextOverflow.Ellipsis); val sub = if (pkgs && n != i.name) i.name else if (!i.dir) size(i.size) + "  ·  " + timeFmt.format(Date(i.time)) else ""; if (sub.isNotEmpty()) Text(sub, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (on) Icon(IcCheck, "已选中", Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) } } } } }
    if (del) Ask("彻底删除 ${sel.size} 项？", "这里没有回收站，删除后找不回来。这些是应用自己的数据，删错了应用可能出问题，甚至丢失存档或下载的内容。", "彻底删除", true, { del = false }) { vm.deleteLocked(sel.toList()) { sel.clear() } } }
@Composable private fun LockedGuide(vm: MainVM) { val c = LocalContext.current; val st = Locked.state; fun app(): Intent? { return c.packageManager.getLaunchIntentForPackage(Locked.APP) }; val step = when (st) { Locked.St.NONE -> 0; Locked.St.OFF, Locked.St.FAIL -> 1; else -> 2 }
    fun web(u: String) = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }.onFailure { vm.message = "打不开" }
    Page("锁住的文件夹", vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Android/data 里的文件被系统锁住。要先装一个免费工具 Shizuku，照下面三步做，不用 root。", Modifier.padding(horizontal = 10.dp), fontSize = 14.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val steps = listOf(Triple("安装 Shizuku", "在应用商店里装。没有商店的，到 GitHub 下载。", "去安装"), Triple("启动 Shizuku", "打开 Shizuku，按它的说明用“无线调试”启动。看到“正在运行”就好了。手机重启后，要再启动一次。", "打开 Shizuku"), Triple("允许 DM文件管理器", if (st == Locked.St.NO) "刚才没有允许。请打开 Shizuku，在“已授权应用”里打开 DM文件管理器。" else "点下面的按钮，再点“始终允许”。", if (st == Locked.St.NO) "打开 Shizuku" else "授权"))
        items(steps.size) { i -> val (t, d, b) = steps[i]; val now = i == step; Panel { Row(Modifier.padding(18.dp, 16.dp)) { Box(Modifier.size(30.dp).background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), Alignment.Center) { if (i < step) Icon(IcCheck, "已完成", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary) else Text("${i + 1}", fontWeight = FontWeight.Bold, color = if (now) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
            Column(Modifier.padding(start = 14.dp)) { Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); if (i >= step) Text(d, Modifier.padding(top = 4.dp), fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (now) Button({ if (i == 0) { if (runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Locked.APP))) }.isFailure) web("https://github.com/RikkaApps/Shizuku/releases") } else if (i == 2 && st == Locked.St.ASK) Locked.ask() else app()?.let { runCatching { c.startActivity(it) } } ?: run { vm.message = "请从桌面打开 Shizuku" } }, Modifier.padding(top = 10.dp)) { Text(b) } } } } }
        if (st == Locked.St.FAIL) item { Text("没连上。请在 Shizuku 里停止后重新启动，再回到这里。", Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
        item { Text("能看到的是应用放在 Android/data 里的文件，例如下载、缓存、游戏数据。聊天记录、登录信息在系统更里面，这样也看不到。", Modifier.padding(horizontal = 14.dp), fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
