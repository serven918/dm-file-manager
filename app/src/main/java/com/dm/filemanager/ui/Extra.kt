package com.dm.filemanager.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import kotlinx.coroutines.*
import java.io.File
import java.util.Date

@Composable private fun Pass(v: String, label: String, err: String?, last: Boolean = true, go: () -> Unit = {}, set: (String) -> Unit) { var see by remember { mutableStateOf(false) }
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true, label = { Text(label) }, isError = err != null, supportingText = err?.let { { Text(it) } },
        trailingIcon = { TextButton({ see = !see }) { Text(if (see) "隐藏" else "显示", fontSize = 13.sp) } }, visualTransformation = if (see) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Done else ImeAction.Next), keyboardActions = KeyboardActions(onDone = { go() })) }

@Composable fun VaultPage(vm: MainVM) { if (vm.vaultKey == null) VaultDoor(vm) else VaultRoom(vm) }

@Composable private fun VaultDoor(vm: MainVM) {
    val c = LocalContext.current; val act = c as? Activity; var turn by remember { mutableIntStateOf(0) }; val new = remember(turn) { !Vault.exists() }; val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var err by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var lost by remember { mutableStateOf(false) }
    val finger = remember(turn) { !new && Finger.on(c) && Finger.can(c) }
    fun go() { if (busy || a.isEmpty()) return
        if (new) { Vault.pwError(a)?.let { err = "密码$it"; return }; if (a != b) { err = "两次输入的不一样"; return } }
        busy = true; scope.launch { if (new) Finger.off(c); err = vm.tryVault(a, new); busy = false } }
    fun touch() { if (act != null) Finger.open(act, { err = it }) { vm.openVault(it) } }
    LaunchedEffect(finger) { if (finger) touch() }
    Page("私密文件夹", vm) { Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Circle(IcLock, Color(0xFF3F51B5), 84.dp); Text(if (new) "设置一个密码" else "输入密码打开", Modifier.padding(top = 18.dp), fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(if (new) "放进来的文件会加密，相册和其他软件都看不到" else "里面的文件都已加密", Modifier.padding(top = 6.dp, bottom = 22.dp), fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Pass(a, if (new) "密码（至少 6 位）" else "密码", if (new) null else err, !new, ::go) { a = it; err = null }
        if (new) { Spacer(Modifier.height(10.dp)); Pass(b, "再输一次", err, true, ::go) { b = it; err = null }
            Text("请一定记住密码。忘记了，里面的文件就再也打不开，谁都帮不了。", Modifier.padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)).padding(14.dp, 10.dp), fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.error) }
        Button(::go, Modifier.padding(top = 18.dp).fillMaxWidth().height(50.dp), enabled = !busy && a.isNotEmpty() && (!new || b.isNotEmpty())) { Text(if (busy) "请稍等…" else if (new) "创建" else "打开", fontSize = 16.sp) }
        if (finger) OutlinedButton(::touch, Modifier.padding(top = 10.dp).fillMaxWidth().height(50.dp)) { Text("用指纹打开", fontSize = 16.sp) }
        if (!new) TextButton({ lost = true }, Modifier.padding(top = 6.dp)) { Text("忘记密码？") }
    } }
    if (lost) AlertDialog({ lost = false }, title = { Text("忘记密码") }, text = { Text("密码没有存在任何地方，所以找不回来。\n\n如果开过指纹：用指纹打开后，可以直接改新密码。\n\n实在想不起来，可以重新开始：旧文件不会删除，会改名成“DM旧私密文件”留在手机里，但没有旧密码就打不开。", lineHeight = 22.sp) },
        confirmButton = { TextButton({ lost = false }) { Text("再想想") } }, dismissButton = { TextButton({ lost = false; vm.run("请稍等", done = { _: File -> Finger.off(c); turn++; a = ""; err = null; vm.message = "可以设置新密码了" }) { Vault.startOver() } }) { Text("重新开始", color = MaterialTheme.colorScheme.error) } })
}

@Composable private fun VaultRoom(vm: MainVM) {
    val c = LocalContext.current; val act = c as? Activity; val items = vm.vaultItems; var sel by remember { mutableStateOf(emptySet<String>()) }; var menu by remember { mutableStateOf(false) }; var dlg by remember { mutableStateOf("") }; var finger by remember { mutableStateOf(Finger.on(c)) }
    val picked = items.orEmpty().filter { it.file.path in sel }; val bytes = picked.sumOf { it.size }
    LaunchedEffect(items) { val all = items.orEmpty().map { it.file.path }.toSet(); sel = sel.intersect(all) }
    BackHandler(sel.isNotEmpty() && LocalTop.current) { sel = emptySet() }
    fun open(i: Vault.Item) { val same = items.orEmpty().filter { Kind.of(it.name) == Kind.IMAGE }
        if (Kind.of(i.name) == Kind.IMAGE) { val k = same.indexOf(i); val from = (k - 5).coerceAtLeast(0); val l = same.subList(from, (k + 6).coerceAtMost(same.size)); vm.peekVault(l, k - from) { fs, at -> vm.push(Screen.Images(fs, at)) } }
        else if (Kind.of(i.name) !in setOf(Kind.VIDEO, Kind.AUDIO) && !i.name.endsWith(".pdf", true) && !isText(i.name)) vm.message = "这种文件要先取出，才能用其他应用打开"
        else vm.peekVault(listOf(i), 0) { fs, _ -> openFile(c, fs[0], vm) } }
    Page(if (sel.isEmpty()) "私密文件夹" else "已选 ${sel.size} 项", vm, {
        if (sel.isNotEmpty()) TextButton({ sel = if (sel.size == items!!.size) emptySet() else items.map { it.file.path }.toSet() }) { Text("全选") }
        else { IconButton({ dlg = "add" }) { Icon(Icons.Default.Add, "添加文件") }
            Box { IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "更多") }
                DropdownMenu(menu, { menu = false }) { @Composable fun M(t: String, f: () -> Unit) = DropdownMenuItem({ Text(t) }, { menu = false; f() })
                    if (act != null && Finger.can(c)) M(if (finger) "关闭指纹" else "用指纹打开") { if (finger) { Finger.off(c); finger = false; vm.message = "已关闭指纹" } else vm.vaultKey?.let { k -> Finger.enable(act, k) { e -> finger = Finger.on(c); vm.message = e ?: "以后可以用指纹打开" } } }
                    M("修改密码") { dlg = "pw" }; M("马上锁上") { vm.lockVault() } } } } },
        { if (sel.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(size(bytes), Modifier.weight(1f)); TextButton({ dlg = "del" }) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }; Button({ vm.unhide(picked) { sel = emptySet() } }) { Text("取出") } } } }) {
        when { items == null -> Wait("正在打开…")
            items.isEmpty() -> Column { Bad(vm); Box(Modifier.weight(1f)) { Empty("还没有私密文件。\n点右上角的“+”，选好文件放进来。", IcLock) } }
            else -> Column { Bad(vm); LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 6.dp, 12.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items, key = { it.file.path }) { i -> val k = i.file.path; val on = k in sel; fun t() { sel = if (on) sel - k else sel + k }; val kind = Kind.of(i.name)
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(kind.color().copy(alpha = 0.16f)).semantics { contentDescription = i.name }.combinedClickable(onClick = { if (sel.isNotEmpty()) t() else open(i) }, onLongClick = ::t), Alignment.Center) {
                        val b = remember(k) { i.thumb?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
                        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else { val g = kind.glyph(); if (g != null) Icon(g, null, Modifier.size(38.dp), tint = kind.color().tone()) else Text(i.name.substringAfterLast('.', "文件").uppercase().take(4), fontWeight = FontWeight.Bold, color = kind.color().tone()) }
                        if (b != null && kind == Kind.VIDEO) Icon(IcVideo, null, Modifier.size(34.dp).background(Color(0x99000000), CircleShape).padding(5.dp), tint = Color.White)
                        if (kind != Kind.IMAGE) Text(i.name, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x8C000000)).padding(7.dp, 4.dp), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (on) Box(Modifier.matchParentSize().background(Color(0x66000000)), Alignment.TopEnd) { Icon(IcCheck, "已选中", Modifier.padding(6.dp).size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) } } } } } }
    }
    if (vm.vaultIn.isNotEmpty() && dlg.isEmpty()) { val l = vm.vaultIn; Ask("放进 ${l.size} 项？", "文件会加密后放进来，原来的位置就没有了，相册里也看不到。需要时可以随时取出，放回原处。", "放进去", onNo = { vm.vaultIn = emptyList() }) { vm.hide(l) } }
    when (dlg) {
        "add" -> AlertDialog({ dlg = "" }, title = { Text("放进什么？") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("长按选中文件，再点“更多操作”里的“放进私密文件夹”。", Modifier.padding(bottom = 6.dp), lineHeight = 21.sp)
            listOf(Kind.IMAGE, Kind.VIDEO, Kind.DOC).forEach { k -> FilledTonalButton({ dlg = ""; vm.push(Screen.Find(k, null)) }, Modifier.fillMaxWidth()) { Text("选${k.label}") } }
            FilledTonalButton({ dlg = ""; vm.openDir(vm.roots[0].second) }, Modifier.fillMaxWidth()) { Text("从文件夹里选") } } }, confirmButton = { TextButton({ dlg = "" }) { Text("取消") } })
        "del" -> Ask("彻底删除 ${picked.size} 个文件？", "不会进回收站，删除后找不回来。", "彻底删除", true, { dlg = "" }) { vm.dropVault(picked) { sel = emptySet() } }
        "pw" -> { var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; val e = Vault.pwError(a)?.takeIf { a.isNotEmpty() }
            AlertDialog({ dlg = "" }, title = { Text("修改密码") }, text = { Column { Pass(a, "新密码（至少 6 位）", e, false) { a = it }; Spacer(Modifier.height(8.dp)); Pass(b, "再输一次", if (b.isNotEmpty() && a != b) "两次输入的不一样" else null) { b = it } } },
                confirmButton = { Button({ val k = vm.vaultKey; dlg = ""; if (k != null) vm.run("正在修改", done = { _: Unit -> vm.message = "密码已修改，请记住新密码" }) { Vault.setPassword(k, a) } }, enabled = a.isNotEmpty() && e == null && a == b) { Text("修改") } }, dismissButton = { TextButton({ dlg = "" }) { Text("取消") } }) }
    }
}
@Composable private fun Bad(vm: MainVM) { if (vm.vaultBad > 0) Text("有 ${vm.vaultBad} 个文件坏了，读不出来", Modifier.padding(20.dp, 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }

/** 右上角圆圈勾选，点图片放大看 */
@Composable private fun Pick(f: File, on: Boolean, m: Modifier, tag: String?, toggle: () -> Unit, open: () -> Unit) = Box(m.clip(RoundedCornerShape(14.dp)).semantics { contentDescription = f.name }.combinedClickable(onClick = open, onLongClick = toggle).then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(14.dp)) else Modifier)) {
    Preview(f, Modifier.fillMaxSize(), 34.dp)
    Text(if (tag != null) "$tag · ${size(f.length())}" else size(f.length()), Modifier.align(Alignment.BottomStart).padding(6.dp).background(Color(0x99000000), RoundedCornerShape(7.dp)).padding(6.dp, 2.dp), color = Color.White, fontSize = 10.5.sp)
    Box(Modifier.align(Alignment.TopEnd).size(42.dp).semantics { contentDescription = "选 ${f.name}" }.clickable(onClick = toggle).padding(8.dp)) { Box(Modifier.fillMaxSize().background(if (on) MaterialTheme.colorScheme.error else Color(0x66000000), CircleShape).border(2.dp, Color.White, CircleShape), Alignment.Center) { if (on) Icon(IcCheck, null, Modifier.size(16.dp), tint = if (LocalDark.current) Color.Black else Color.White) } } }

@Composable fun PhotosPage(vm: MainVM) {
    val c = LocalContext.current; var tab by remember { mutableIntStateOf(0) }; var quick by remember { mutableStateOf<Photos.Quick?>(null) }; var looks by remember { mutableStateOf<Pair<List<List<File>>, List<File>>?>(null) }
    var step by remember { mutableStateOf(0 to 0) }; var err by remember { mutableStateOf<String?>(null) }; var sel by remember { mutableStateOf(emptySet<File>()) }; var ask by remember { mutableStateOf(false) }
    LaunchedEffect(vm.version) { val ctx = currentCoroutineContext(); val p = Progress({ !ctx.isActive })
        // 删完马上从列表里去掉，再重新分析（分析过的有记录，很快）
        looks = looks?.let { l -> withContext(Dispatchers.IO) { l.first.map { g -> g.filter { it.exists() } }.filter { it.size > 1 } to l.second.filter { it.exists() } } }
        val r = withContext(Dispatchers.IO) { runCatching {
            fun all(k: Kind) = vm.index(k).ifEmpty { ArrayList<File>().also { o -> vm.roots.forEach { r -> Search.walk(r.second, p, false) { f -> if (Kind.of(f.name) == k && "/Android/" !in f.path) o += f } } } }.filter { "/." !in it.path && "/Android/" !in it.path }
            val q = Photos.quick(all(Kind.IMAGE), all(Kind.VIDEO)); withContext(Dispatchers.Main) { quick = q }
            val l = Photos.looks(q.photos, File(c.filesDir, "looks.txt"), p) { a, b -> if (a % 10 == 0 || a == b) step = a to b }; Photos.similar(l, p) to Photos.blurred(l) } }
        r.onSuccess { looks = it }.onFailure { if (it !is Cancelled && it !is CancellationException) { Log.add("照片清理", it); err = "分析失败，请退出后重试" } } }
    val q = quick; val sim = looks?.first; val blur = looks?.second
    val lists = listOf(sim?.flatten(), blur, q?.shots, q?.videos); val cur = lists[tab]
    LaunchedEffect(cur) { if (cur != null) sel = sel.intersect(cur.toSet()) }
    fun t(f: File) { sel = if (f in sel) sel - f else sel + f }
    val whole = tab == 0 && sim.orEmpty().any { g -> g.all { it in sel } }; val bytes = remember(sel) { sel.sumOf { it.length() } }
    Page("照片清理", vm, { if (tab != 0 && !cur.isNullOrEmpty()) TextButton({ sel = if (sel.size == cur.size) emptySet() else cur.toSet() }) { Text("全选") } }, { if (sel.isNotEmpty()) DeleteBar(sel.size, bytes, if (whole) "每组至少要留一张" else null) { ask = true } }) { Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("相似照片", "模糊照片", "旧截图", "大视频").forEachIndexed { i, n -> val k = if (i == 0) sim?.size else lists[i]?.size
            FilterChip(tab == i, { tab = i; sel = emptySet() }, { Text(n + if (k != null) " $k" else "") }) } }
        when {
            cur == null && err != null -> Empty(err!!, IcImage)
            cur == null -> Wait(if (step.second > 0) "正在分析照片 ${step.first} / ${step.second}\n第一次会慢一些，可以先看“旧截图”和“大视频”" else "正在查找…")
            cur.isEmpty() -> Empty(listOf("没有相似的照片", "没有明显模糊的照片", "没有 30 天前的截图", "没有超过 100 MB 的视频")[tab], IcImage)
            tab == 0 -> LazyColumn(contentPadding = PaddingValues(12.dp, 6.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Column(Modifier.padding(horizontal = 8.dp)) { Text("看起来差不多的照片。点图片放大比较，点右上角圆圈选要删的。", fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton({ sel = sim!!.flatMap { it.drop(1) }.toSet() }, Modifier.padding(top = 6.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = raised(), contentColor = MaterialTheme.colorScheme.primary)) { Text("每组只留第一张") } } }
                items(sim!!, key = { it[0].path }) { g -> Panel { Text("${g.size} 张相似", Modifier.padding(18.dp, 14.dp, 18.dp, 8.dp), fontWeight = FontWeight.SemiBold)
                    LazyRow(contentPadding = PaddingValues(14.dp, 0.dp, 14.dp, 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(g, key = { it.path }) { f -> Pick(f, f in sel, Modifier.size(132.dp), if (f == g[0]) "建议留" else null, { t(f) }) { openFile(c, f, vm, g) } } } } } }
            else -> Column { Text(listOf("", "可能拍糊了，最糊的排在前面。机器判断会有错，删之前点开看看。", "30 天以前的截图，最旧的排在前面。", "超过 100 MB 的视频，最大的排在前面。")[tab], Modifier.padding(20.dp, 6.dp), fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { items(cur, key = { it.path }) { f -> Pick(f, f in sel, Modifier.aspectRatio(1f), null, { t(f) }) { openFile(c, f, vm, cur) } } } }
        } } }
    if (ask) Erase(vm, sel.toList(), bytes, close = { ask = false }) { sel = emptySet() }
}

@Composable fun TidyPage(vm: MainVM) {
    val r by scan(vm.version) { Tidy.plan(vm.downloads, 2 * 60_000L).toList() to Tidy.history(vm.tidyLog) }; val plan = r?.getOrNull()?.first; val runs = r?.getOrNull()?.second.orEmpty()
    Page("整理下载", vm) { if (r == null) Wait("正在查看…") else LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Panel { Column(Modifier.padding(18.dp, 16.dp)) { Text("放到各自的文件夹", fontWeight = FontWeight.Bold, fontSize = 17.sp); Text("只整理直接放在“下载”里的文件，已有的文件夹不动。", Modifier.padding(top = 4.dp, bottom = 10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (plan.isNullOrEmpty()) Text("现在很整齐，没有要整理的", Modifier.padding(vertical = 8.dp)) else { plan.forEach { (k, l) -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Circle(if (k == Kind.DOC) IcDoc else k.glyph(), k.color(), 38.dp, "APK"); Text("下载 / ${k.label}", Modifier.padding(start = 12.dp).weight(1f)); Text("${l.size} 个", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                Button({ vm.run("正在整理", done = { n: Int -> vm.message = "整理好了 $n 个文件" }) { p -> Tidy.run(vm.downloads, vm.tidyLog, 2 * 60_000L, false, p) } }, Modifier.padding(top = 10.dp).fillMaxWidth().height(48.dp)) { Text("现在整理", fontSize = 15.5.sp) } } } } }
        item { Panel { Row(Modifier.padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Text("自动整理", fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Text("每天自动整理放了一天以上的文件。整理后，浏览器的下载记录里可能点不开，到这里找就行。", Modifier.padding(top = 3.dp), fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Switch(vm.tidyAuto, vm::switchTidy, Modifier.semantics { contentDescription = "自动整理" }) } } }
        if (runs.isNotEmpty()) item { Panel { Text("整理记录", Modifier.padding(18.dp, 14.dp, 18.dp, 4.dp), fontWeight = FontWeight.SemiBold)
            runs.forEach { x -> Row(Modifier.fillMaxWidth().padding(18.dp, 4.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("${x.moves.size} 个文件"); Text(timeFmt.format(Date(x.time)) + if (x.auto) "  ·  自动" else "", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                TextButton({ vm.run("正在放回", done = { n: Int -> vm.message = "已放回 $n 个文件" }) { Tidy.undo(x, vm.tidyLog) } }) { Text("撤销") } } }; Spacer(Modifier.height(8.dp)) } }
    } }
}
