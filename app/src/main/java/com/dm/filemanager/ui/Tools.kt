package com.dm.filemanager.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Pc
import kotlinx.coroutines.*
import java.io.File
import java.util.Date

/** 离开页面就自动停止的后台扫描 */
@Composable fun <T> scan(version: Int, vararg keys: Any?, prune: ((T) -> T)? = null, block: (Progress) -> T): State<Result<T>?> {
    // 只是刷新时先留着旧结果，看到的位置不会跳；换了内容才重新等
    val st = remember(*keys) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(version, *keys) { val ctx = currentCoroutineContext()
        // 先把已经不在的文件从旧结果里去掉，马上能看到变化，再慢慢重新扫描
        val old = st.value?.getOrNull(); if (old != null && prune != null) st.value = Result.success(withContext(Dispatchers.IO) { prune(old) })
        val r = withContext(Dispatchers.IO) { runCatching { block(Progress({ !ctx.isActive })) } }; st.value = r }
    return st
}
@Composable fun Wait(t: String) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Box(Modifier.size(92.dp).background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { CircularProgressIndicator(Modifier.size(44.dp), strokeWidth = 4.dp) }
    Text(t, Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
private class Query(val name: String, val kind: Kind?, val content: String)
@Composable fun Find(vm: MainVM, s: Screen.Find) {
    val c = LocalContext.current
    var name by remember { mutableStateOf("") }; var content by remember { mutableStateOf("") }; var kind by remember { mutableStateOf(s.kind) }
    var q by remember { mutableStateOf(if (s.kind != null) Query("", s.kind, "") else null) }
    val hits = remember { mutableStateListOf<File>() }; val sel = remember { mutableStateListOf<File>() }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(q, vm.version) {
        val x = q ?: return@LaunchedEffect; busy = true; sel.clear()
        if (hits.isNotEmpty()) { val old = hits.toList(); val gone = withContext(Dispatchers.IO) { old.filterNot { it.exists() }.toSet() }; if (gone.isNotEmpty()) hits.removeAll { it in gone } }
        // 分类先显示系统已有的清单，再在后台完整扫一遍补上漏掉的
        if (hits.isEmpty() && s.kind != null && x.name.isEmpty() && x.content.isEmpty()) { val fast = withContext(Dispatchers.IO) { vm.index(s.kind) }; if (fast.isNotEmpty()) hits.addAll(fast) }
        val ctx = currentCoroutineContext()
        val l = withContext(Dispatchers.IO) { val out = ArrayList<File>(); runCatching { Search.find(s.dir?.let(::listOf) ?: vm.roots.map { it.second }, x.name, x.kind, x.content, Progress({ !ctx.isActive })) { out += it } }
            FileOps.sorted(out, SortBy.TIME, true) }
        if (hits.toList() != l) { hits.clear(); hits.addAll(l); val all = l.toSet(); sel.removeAll { it !in all } }; busy = false
    }
    val go = { if (name.isNotBlank() || content.isNotBlank() || kind != null) q = Query(name.trim(), kind, content.trim()) }
    Page(if (sel.isNotEmpty()) "已选 ${sel.size} 项" else s.task?.let { taskName(it) } ?: s.kind?.label ?: s.dir?.let { "在“${it.name}”里搜索" } ?: "搜索", vm,
        { if (hits.isNotEmpty()) TextButton({ if (sel.size == hits.size) sel.clear() else { sel.clear(); sel.addAll(hits) } }) { Text("全选") } },
        { if (sel.isNotEmpty()) { if (s.task != null) TaskBar(vm, s.task, sel) { sel.clear() } else Actions(vm, sel, null, null) { sel.clear() } } }) {
        Column {
            if (s.kind == null) { Panel(Modifier.padding(12.dp, 4.dp, 12.dp, 6.dp)) { Column(Modifier.padding(14.dp)) {
                val ka = KeyboardActions(onSearch = { go() }); val ko = KeyboardOptions(imeAction = ImeAction.Search); val on = name.isNotBlank() || content.isNotBlank() || kind != null
                @Composable fun F(v: String, h: String, i: androidx.compose.ui.graphics.vector.ImageVector, set: (String) -> Unit) = TextField(v, set, Modifier.fillMaxWidth(), placeholder = { Text(h, fontSize = 14.5.sp) }, leadingIcon = { Icon(i, null, Modifier.size(22.dp)) }, trailingIcon = if (v.isEmpty()) null else { { IconButton({ set("") }) { Icon(androidx.compose.material.icons.Icons.Default.Close, "清除", Modifier.size(20.dp)) } } }, singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = ko, keyboardActions = ka,
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f), unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)))
                F(name, "文件名", androidx.compose.material.icons.Icons.Default.Search) { name = it }; Spacer(Modifier.height(8.dp)); F(content, "文本文件里的文字", IcDoc) { content = it }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sh = androidx.compose.foundation.shape.CircleShape; FilterChip(kind == null, { kind = null }, { Text("全部") }, shape = sh); Kind.entries.filter { it != Kind.OTHER }.forEach { k -> FilterChip(kind == k, { kind = k }, { Text(k.label) }, shape = sh) } }
                Button({ go() }, Modifier.padding(top = 6.dp).fillMaxWidth().height(46.dp), enabled = on) { Text("搜索", fontSize = 15.sp) }
            } } }
            when { busy && hits.isEmpty() -> Wait("正在查找…"); q == null -> Empty("输入文件名或文字，或者选一个类型", androidx.compose.material.icons.Icons.Default.Search); hits.isEmpty() -> Empty("没有找到", androidx.compose.material.icons.Icons.Default.Search)
                else -> { Text("${hits.size} 项" + if (busy) "，正在补全…" else "", Modifier.padding(16.dp, 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (s.kind == Kind.IMAGE || s.kind == Kind.VIDEO) PhotoWall(hits, sel, { f -> if (sel.isNotEmpty() || s.task != null) { if (!sel.remove(f)) sel += f } else openFile(c, f, vm, hits.toList()) }) { f -> if (!sel.remove(f)) sel += f }
                    else { val ls = rememberLazyListState(); KeepVisible(ls, sel.isNotEmpty(), sel.lastOrNull()?.path); LazyColumn(state = ls, contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 20.dp)) { itemsIndexed(hits, key = { _, f -> f.path }) { k, f -> FileRow(f, f in sel, false, true, edge = (if (k == 0) 1 else 0) + (if (k == hits.lastIndex) 2 else 0), onClick = { if (sel.isNotEmpty()) { if (!sel.remove(f)) sel += f } else if (f.isDirectory) vm.openDir(f) else openFile(c, f, vm, hits.toList()) }) { if (!sel.remove(f)) sel += f } } } } } }
        }
    }
}

@Composable fun Duplicates(vm: MainVM) {
    val r by scan(vm.version, prune = { o: List<List<File>> -> o.map { g -> g.filter { it.exists() } }.filter { it.size > 1 } }) { p -> Search.duplicates(vm.roots.map { it.second }, p) }; var sel by remember { mutableStateOf(emptySet<File>()) }; var ask by remember { mutableStateOf(false) }; val c = LocalContext.current
    val groups = r?.getOrNull(); LaunchedEffect(groups) { if (groups != null) sel = sel.intersect(groups.flatten().toSet()) }
    // 每组至少留一份，防止全删
    val whole = groups.orEmpty().any { g -> g.all { it in sel } }; val bytes = remember(sel) { sel.sumOf { it.length() } }
    fun t(f: File) { sel = if (f in sel) sel - f else sel + f }
    Page("重复文件", vm, bottom = { if (sel.isNotEmpty()) DeleteBar(sel.size, bytes, if (whole) "每组至少要留一份" else null) { ask = true } }) {
        when { r == null -> Wait("正在比对文件内容，文件多时要等一会儿"); groups == null -> Empty(r!!.exceptionOrNull()?.message ?: "扫描失败"); groups.isEmpty() -> Empty("没有重复的文件", IcCopy)
            else -> LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Column(Modifier.padding(horizontal = 8.dp)) { Text("内容完全一样的文件。点预览图放大看，点下面选要删的。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton({ sel = groups.flatMap { it.drop(1) }.toSet() }, Modifier.padding(top = 6.dp)) { Text("每组只留最早的一份") } } }
                items(groups, key = { it[0].path }) { g -> Panel {
                    Text("${g.size} 份相同，每份 ${size(g[0].length())}", Modifier.padding(18.dp, 14.dp, 18.dp, 8.dp), fontWeight = FontWeight.SemiBold)
                    LazyRow(contentPadding = PaddingValues(14.dp, 0.dp, 14.dp, 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(g, key = { it.path }) { f -> val on = f in sel
                        Column(Modifier.width(140.dp)) {
                            Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(16.dp)).clickable { openFile(c, f, vm) }.then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp)) else Modifier)) { Preview(f, Modifier.fillMaxSize(), 48.dp, true) }
                            Text(f.name, Modifier.padding(4.dp, 7.dp, 4.dp, 0.dp), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pretty(f.parentFile!!) + "\n" + timeFmt.format(Date(f.lastModified())), Modifier.padding(horizontal = 4.dp), fontSize = 11.sp, lineHeight = 15.sp, maxLines = 3, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FilterChip(on, { t(f) }, { Text(if (on) "要删除" else "保留") }, leadingIcon = if (on) { { Icon(IcCheck, null, Modifier.size(18.dp)) } } else null, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.error, selectedLabelColor = MaterialTheme.colorScheme.surface, selectedLeadingIconColor = MaterialTheme.colorScheme.surface))
                        } } } } } } }
    }
    if (ask) Erase(vm, sel.toList(), bytes, close = { ask = false }) { sel = emptySet() }
}

@Composable fun Space(vm: MainVM) {
    var root by remember { mutableStateOf(vm.roots[0].second) }; val c = LocalContext.current; var sel by remember { mutableStateOf(emptySet<File>()) }; var ask by remember { mutableStateOf(false) }
    val r by scan(vm.version, root, prune = { o: Search.Space -> Search.Space(o.kinds, o.folders.filter { it.first.exists() }, o.big.filter { it.exists() }) }) { p -> Search.space(root, p) }; val s = r?.getOrNull(); LaunchedEffect(s) { if (s != null) sel = sel.intersect(s.big.toSet()) }
    val bytes = remember(sel) { sel.sumOf { it.length() } }; fun t(f: File) { sel = if (f in sel) sel - f else sel + f }
    Page("空间分析", vm, bottom = { if (sel.isNotEmpty()) DeleteBar(sel.size, bytes) { ask = true } }) {
        when { r == null -> Wait("正在统计…"); s == null -> Empty("扫描失败")
            else -> LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.roots.size > 1) item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { vm.roots.forEach { (n, d) -> FilterChip(d == root, { root = d }, { Text(n) }) } } }
                val kinds = s.kinds.toList().filter { it.second > 0 }.sortedByDescending { it.second }; val total = kinds.sumOf { it.second }.coerceAtLeast(1)
                item { Panel { Column(Modifier.padding(20.dp, 18.dp, 20.dp, 8.dp)) { Text(size(total), fontSize = 32.sp, fontWeight = FontWeight.Bold); Text("你的文件一共占用，不含应用和系统", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 16.dp).fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp))) { kinds.filter { it.second * 100 >= total }.forEach { (k, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().padding(end = 2.dp).background(k.color())) } } }
                    kinds.forEach { (k, n) -> Row(Modifier.fillMaxWidth().then(if (k != Kind.OTHER) Modifier.clickable { vm.push(Screen.Find(k, null)) } else Modifier).padding(20.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(11.dp).background(k.color(), RoundedCornerShape(4.dp))); Text(k.label, Modifier.weight(1f).padding(start = 12.dp)); Text(size(n), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(if (k != Kind.OTHER) "  ›" else "   ", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    Spacer(Modifier.height(8.dp)) } }
                item { Column { Head("最大的文件夹"); Panel { s.folders.take(8).forEach { (d, n) -> Row(Modifier.fillMaxWidth().clickable { vm.openDir(d) }.padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { FileIcon(d, true, 34.dp); Text(d.name, Modifier.weight(1f).padding(horizontal = 14.dp), maxLines = 1); Text(size(n), color = MaterialTheme.colorScheme.onSurfaceVariant); Text("  ›", color = MaterialTheme.colorScheme.onSurfaceVariant) } } } } }
                item { Column { Head("最大的文件（勾选后可以删除）"); Panel { s.big.forEach { f -> FileRow(f, f in sel, false, true, { openFile(c, f, vm, s.big) }, { t(f) }) { t(f) } } } } }
            } }
    }
    if (ask) Erase(vm, sel.toList(), bytes, close = { ask = false }) { sel = emptySet() }
}

private fun alive(l: List<Search.Junk>) = l.map { j -> Search.Junk(j.label, j.note, j.files.filter { it.exists() }, j.safe, j.sizes, j.emptyOnly, j.keep) }.filter { it.files.isNotEmpty() }
/** 分组勾选删除：垃圾清理、应用文件夹、应用残留共用 */
@Composable fun Groups(vm: MainVM, title: String, r: Result<List<Search.Junk>>?, wait: String, empty: String, expand: Boolean = false, top: @Composable () -> Unit = {}) {
    val c = LocalContext.current; val l = r?.getOrNull(); var sel by remember { mutableStateOf(emptySet<File>()) }; var open by remember { mutableStateOf(emptySet<String>()) }; var ask by remember { mutableStateOf(false) }
    LaunchedEffect(l != null) { if (expand && l != null) open = l.map { it.label }.toSet() }
    LaunchedEffect(l) { if (l != null) sel = l.filter { it.safe }.flatMap { it.files }.toSet() }
    val bytes = remember(sel, l) { l.orEmpty().sumOf { j -> j.files.sumOf { if (it in sel) j.size(it) else 0L } } }
    Page(title, vm, bottom = { if (sel.isNotEmpty() && l != null) DeleteBar(sel.size, bytes) { ask = true } }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp)) {
            item { top() }
            if (r == null) item { Box(Modifier.fillMaxWidth().height(260.dp)) { Wait(wait) } } else if (l == null) item { Box(Modifier.height(200.dp)) { Empty(r.exceptionOrNull()?.message ?: "扫描失败") } } else if (l.isEmpty()) item { Box(Modifier.height(200.dp)) { Empty(empty) } }
            l.orEmpty().forEach { j -> val n = j.files.count { it in sel }; val exp = j.label in open
                item(j.label) { Panel(Modifier.padding(top = 12.dp)) { Row(Modifier.fillMaxWidth().clickable { open = if (exp) open - j.label else open + j.label }.padding(6.dp, 10.dp, 18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TriStateCheckbox(if (n == 0) androidx.compose.ui.state.ToggleableState.Off else if (n == j.files.size) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Indeterminate, { sel = if (n == j.files.size) sel - j.files.toSet() else sel + j.files })
                    Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Text("${j.label}（${j.files.size}）", fontWeight = FontWeight.SemiBold)
                        Text(if (j.safe) "建议删除" else if (j.keep) "建议保留" else "先看看", Modifier.padding(start = 8.dp).background(if (j.safe) MaterialTheme.colorScheme.error.copy(alpha = 0.16f) else if (j.keep) Color(0x3322A55B) else Color(0x33E0A11B), RoundedCornerShape(8.dp)).padding(7.dp, 1.dp), fontSize = 11.sp) }
                        Text(j.note, fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(if (exp) "收起" else "点开查看", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.primary) }
                    Text(size(j.bytes), Modifier.padding(start = 8.dp)) } } }
                if (exp) items(j.files.take(500), key = { j.label + it.path }) { f -> fun t() { sel = if (f in sel) sel - f else sel + f }
                    FileRow(f, f in sel, false, true, { if (f.isDirectory) vm.openDir(f, true) else openFile(c, f, vm, j.files) }, ::t, j.size(f), edge = 0, tag = if ("/." in f.path) "隐藏" else null, onLong = ::t) }
                if (exp && j.files.size > 500) item { Text("只列出最大的 500 个，其余可以点上面的文件夹查看", Modifier.padding(16.dp, 8.dp), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    if (ask) Erase(vm, sel.toList(), bytes, l.orEmpty().filter { it.emptyOnly }.flatMap { it.files }.toSet(), { ask = false })
}
@Composable fun JunkPage(vm: MainVM) { val r by scan(vm.version, prune = ::alive) { p -> Search.junk(vm.roots.map { it.second }, p) }; Groups(vm, "垃圾清理", r, "正在扫描…", "很干净，没有需要清理的") }

/** 应用占用：打开了“使用情况访问”就能看到完整大小，否则只有安装包大小 */
class AppSize(val app: Long, val data: Long, val cache: Long, val full: Boolean) { val sum get() = app + data }
fun usageOn(c: android.content.Context): Boolean = runCatching { val m = c.getSystemService(android.app.AppOpsManager::class.java); @Suppress("DEPRECATION")
    m.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName) == android.app.AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
fun appSize(c: android.content.Context, a: ApplicationInfo, on: Boolean): AppSize = (if (on) runCatching { c.getSystemService(android.app.usage.StorageStatsManager::class.java).queryStatsForPackage(a.storageUuid, a.packageName, android.os.Process.myUserHandle()).let { AppSize(it.appBytes, it.dataBytes, it.cacheBytes, true) } }.getOrNull() else null)
    ?: AppSize(apks(a).sumOf { it.length() }, 0, 0, false)
private fun askUsage(c: android.content.Context) { val i = Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS); try { c.startActivity(Intent(i).setData(Uri.parse("package:${c.packageName}"))) } catch (e: Exception) { runCatching { c.startActivity(i) } } }
/** 不是从商店装的软件，安卓 13/15 以后会把“使用情况访问”锁住，要先在应用信息里解除；从设置回来授权成功会自动关闭 */
@Composable fun UsageGuide(close: () -> Unit) { val c = LocalContext.current
    AlertDialog(onDismissRequest = close, title = { Text("看完整大小要开权限") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        @Composable fun S(n: String, t: String, d: String, b: String?, f: () -> Unit) = Row { Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { Text(n, color = MaterialTheme.colorScheme.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            Column(Modifier.padding(start = 12.dp)) { Text(t, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface); Text(d, Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 19.sp); if (b != null) FilledTonalButton(f, Modifier.padding(top = 6.dp)) { Text(b) } } }
        S("1", "先试着打开开关", "找到“DM文件管理器”，打开开关。能打开就完成了。", "打开权限页面") { askUsage(c) }
        S("2", "打不开或是灰色", "先在第 1 步点一下那个开关，再到应用信息页，点右上角“⋮”，选“允许受限制的设置”。", "打开应用信息") { c.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))) }
        S("3", "再做一次第 1 步", "这时开关就能打开了。回到这里会自动显示完整大小。", null) {}
    } }, confirmButton = { TextButton(close) { Text("关闭") } }) }
private class DirRow(val pkg: String, val name: String, val size: AppSize, val dirs: Int, val icon: androidx.compose.ui.graphics.ImageBitmap?)

@Composable fun AppDirsPage(vm: MainVM) { val c = LocalContext.current; var q by remember { mutableStateOf("") }; val on = remember(vm.version) { usageOn(c) }
    val r by scan(vm.version, on) { p -> val pm = c.packageManager; val roots = vm.roots.map { it.second }; pm.getInstalledApplications(0).filter { (it.flags and ApplicationInfo.FLAG_SYSTEM == 0 || pm.getLaunchIntentForPackage(it.packageName) != null) }.map { a -> p.check()
        val n = a.loadLabel(pm).toString(); DirRow(a.packageName, n, appSize(c, a, on), AppFiles.folders(roots, a.packageName, n).size, runCatching { a.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()) }.sortedByDescending { it.size.sum } }
    val l = r?.getOrNull(); var guide by remember { mutableStateOf(false) }; if (guide && !on) UsageGuide { guide = false }
    Page("应用文件夹", vm, { if (!on) TextButton({ guide = true }) { Text("完整大小") } }) { if (r == null) Wait("正在统计应用大小…") else if (l == null) Empty("读取失败") else { val show = l.filter { it.name.contains(q, true) }
        LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp)) {
            item { SearchBox(q, "查找应用") { q = it } }
            if (Build.VERSION.SDK_INT >= 30) item { LockedCard(vm) }
            item { Spacer(Modifier.height(12.dp)) }
            itemsIndexed(show, key = { _, a -> a.pkg }) { k, a -> val t = if (k == 0) 20.dp else 0.dp; val b = if (k == show.lastIndex) 20.dp else 0.dp
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(t, t, b, b)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { vm.push(Screen.AppDir(a.pkg, a.name)) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    a.icon?.let { Image(it, null, Modifier.size(46.dp)) }; Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (a.size.full) "数据 ${size(a.size.data)}  ·  缓存 ${size(a.size.cache)}" else if (a.dirs > 0) "${a.dirs} 个文件夹能打开" else "没有能打开的文件夹", fontSize = 12.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(size(a.size.sum), fontWeight = FontWeight.SemiBold, fontSize = 14.sp); Text("  ›", color = MaterialTheme.colorScheme.onSurfaceVariant) } } } } } }
@Composable fun AppDirPage(vm: MainVM, s: Screen.AppDir) { val c = LocalContext.current
    val dirs by scan(vm.version, s.pkg) { p -> AppFiles.folders(vm.roots.map { it.second }, s.pkg, s.name).map { d -> var n = 0L; Search.walk(d, p) { n += it.length() }; d to n } }
    val l = dirs?.getOrNull(); val r by scan(vm.version, l?.map { it.first.path }, prune = ::alive) { p -> l?.let { AppFiles.suggest(it.map { x -> x.first }, p) } ?: emptyList() }
    val sz = remember(vm.version, s.pkg) { runCatching { appSize(c, c.packageManager.getApplicationInfo(s.pkg, 0), usageOn(c)) }.getOrNull() }
    val shut = Build.VERSION.SDK_INT >= 30 && l.orEmpty().none { "/Android/data/" in it.first.path }
    val see = l.orEmpty().filter { it.second > 0 }; val mute = MaterialTheme.colorScheme.onSurfaceVariant
    Groups(vm, s.name, if (l == null) null else r, "正在检查文件…", "这个应用没有在公共文件夹里放文件", true) {
        // 第一块：应用自己的空间，系统锁住，只能去系统或应用里清
        sz?.let { z -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(LocalGrad.current)).padding(20.dp, 16.dp)) {
            Text(if (z.full) "应用自己占用" else "安装包大小", color = Color(0xE6FFFFFF), fontSize = 13.sp); Text(size(z.sum), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            if (z.full) Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf("应用" to z.app, "数据" to z.data - z.cache, "缓存" to z.cache).forEach { (n, v) -> Column { Text(size(v.coerceAtLeast(0)), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Text(n, color = Color(0xE6FFFFFF), fontSize = 12.sp) } } } } }
        if (shut) Panel(Modifier.padding(top = 12.dp)) { Column(Modifier.padding(18.dp, 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(IcLock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary); Text("这部分被系统锁住，这里看不到文件", Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold) }
            Text("缓存：点“清缓存”，进去后点“存储”→“清除缓存”。不要点“清除数据”，那会删掉登录和聊天记录。", Modifier.padding(top = 8.dp), fontSize = 13.sp, lineHeight = 19.sp, color = mute)
            Text(if (s.pkg == "com.tencent.mm") "数据：在微信里点“我”→“设置”→“通用”→“存储空间”。清缓存不影响聊天记录；“聊天记录”那一项会删掉聊天里的内容，先看清楚。" else "数据：打开应用，在它的设置里找“存储空间”或“清理缓存”。", Modifier.padding(top = 6.dp), fontSize = 13.sp, lineHeight = 19.sp, color = mute)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { val p = PaddingValues(8.dp, 0.dp)
                Button({ c.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${s.pkg}"))) }, Modifier.weight(1f), contentPadding = p) { Text(if (sz?.full == true) "清缓存 ${size(sz.cache)}" else "清缓存", maxLines = 1) }
                c.packageManager.getLaunchIntentForPackage(s.pkg)?.let { go -> FilledTonalButton({ runCatching { c.startActivity(go) } }, Modifier.weight(1f), contentPadding = p) { Text("打开" + s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) } } } } }
        // 第二块：公共文件夹里的，可以直接看和删
        Row(Modifier.padding(14.dp, 22.dp, 14.dp, 0.dp), verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { Text("能在这里删的", fontSize = 17.sp, fontWeight = FontWeight.Bold); Text("公共文件夹里的文件，和上面分开算", fontSize = 12.5.sp, color = mute) }; Text(size(see.sumOf { it.second }), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.primary) }
        if (see.isNotEmpty()) Panel(Modifier.padding(top = 10.dp)) { see.forEach { (d, n) -> Row(Modifier.fillMaxWidth().clickable { vm.openDir(d, true) }.padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { FileIcon(d, true, 38.dp); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(pretty(d.parentFile!!), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = mute) }; Text(size(n) + "  ›", color = mute) } } } } }
@Composable fun SearchBox(q: String, hint: String, set: (String) -> Unit) = TextField(q, set, Modifier.fillMaxWidth().padding(horizontal = 14.dp), placeholder = { Text(hint) }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(28.dp),
    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest))

@Composable fun TrashPage(vm: MainVM) {
    val r by scan(vm.version) { Trash.list() }; var one by remember { mutableStateOf<Trash.Item?>(null) }; var all by remember { mutableStateOf(false) }
    val l = r?.getOrNull()
    Page("回收站", vm, { if (!l.isNullOrEmpty()) TextButton({ all = true }) { Text("清空", color = MaterialTheme.colorScheme.error) } }) {
        when { l == null -> Wait("正在读取…"); l.isEmpty() -> Empty("回收站是空的", androidx.compose.material.icons.Icons.Default.Delete)
            else -> LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Panel { Row(Modifier.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Circle(androidx.compose.material.icons.Icons.Default.Delete, Color(0xFF6B7684), 44.dp); Column(Modifier.padding(start = 14.dp)) { Text("${l.size} 项在回收站", fontWeight = FontWeight.SemiBold); Text("还占着空间，清空后才会腾出来", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
                items(l, key = { it.id }) { i -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { FileIcon(i.file, i.file.isDirectory, 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(i.origin.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${timeFmt.format(Date(i.time))}  原位置 ${i.origin.parentFile?.name}", fontSize = 12.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                TextButton({ vm.run("正在还原", done = { f: File -> vm.message = "已还原到 ${f.parentFile?.name}" }) { Trash.restore(i) } }) { Text("还原") }
                TextButton({ one = i }) { Text("删除", color = MaterialTheme.colorScheme.error) } } } } }
    }
    one?.let { i -> Ask("彻底删除？", "“${i.origin.name}”将无法找回。", "彻底删除", true, { one = null }) { vm.run("正在删除") { Trash.purge(i, it) } } }
    if (all) Ask("清空回收站？", "${l.orEmpty().size} 项将全部彻底删除，无法找回。", "清空", true, { all = false }) { vm.run("正在清空") { p -> l.orEmpty().forEach { Trash.purge(it, p) } } }
}

private class AppRow(val pkg: String, val name: String, val info: ApplicationInfo, val bytes: Long, val icon: androidx.compose.ui.graphics.ImageBitmap?)
@Composable fun AppsPage(vm: MainVM) {
    val c = LocalContext.current; var q by remember { mutableStateOf("") }
    val r by scan(vm.version) { val pm = c.packageManager
        pm.getInstalledApplications(0).filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != c.packageName }.map { a ->
            AppRow(a.packageName, a.loadLabel(pm).toString(), a, apks(a).sumOf { it.length() }, runCatching { a.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()) }.sortedByDescending { it.bytes } }
    val l = r?.getOrNull()
    Page("应用管理", vm) { if (r == null) Wait("正在读取…") else if (l == null) Empty("读取失败") else Column {
        SearchBox(q, "查找应用") { q = it }
        Text("“提取APK”会把安装包存到 DM备份 文件夹，可以分享或以后重装；不包含应用里的数据和聊天记录。", Modifier.padding(16.dp, 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(l.filter { it.name.contains(q, true) || it.pkg.contains(q, true) }, key = { it.pkg }) { a -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            a.icon?.let { Image(it, null, Modifier.size(42.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(size(a.bytes), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton({ vm.run("正在提取APK", done = { f: File -> vm.message = "已保存到 DM备份/${f.name}" }) { p -> backup(a.info, a.name, vm.roots[0].second, p) } }) { Text("提取APK") }
            TextButton({ @Suppress("DEPRECATION") c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))) }) { Text("卸载", color = MaterialTheme.colorScheme.error) } } } }
    } }
}
private fun apks(a: ApplicationInfo) = (listOf(a.sourceDir) + a.splitSourceDirs.orEmpty()).filterNotNull().map(::File)
/** 单个安装包存为 .apk；拆分安装包打包成 .apks */
fun backup(a: ApplicationInfo, name: String, root: File, p: Progress): File {
    val dir = File(root, "DM备份").apply { mkdirs() }; val l = apks(a); val safe = name.replace(Regex("[/\\\\:*?\"<>|\\p{Cntrl}]"), "_").take(60)
    val out = FileOps.unique(dir, safe + if (l.size == 1) ".apk" else ".apks")
    if (l.size > 1) Archives.create(l, out, null, p)
    else try { l[0].inputStream().use { i -> out.outputStream().use { o -> val b = ByteArray(256 * 1024); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); p.add(n, name) } } } } catch (e: Exception) { out.delete(); throw e }
    return out
}

@Composable fun PcPage(vm: MainVM) {
    val c = LocalContext.current; val u = Pc.url
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { Pc.start(c) }
    var wait by remember { mutableStateOf(false) }; LaunchedEffect(u, Pc.error) { if (u != null || Pc.error != null) wait = false }; LaunchedEffect(wait) { if (wait) { delay(8000); wait = false } }
    val on = u != null; val open = { wait = true; if (Build.VERSION.SDK_INT >= 33) perm.launch(android.Manifest.permission.POST_NOTIFICATIONS) else Pc.start(c) }
    fun copy(t: String, n: String) { c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(n, t)); vm.message = "已复制$n" }
    Page("电脑连接", vm) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp, 6.dp, 14.dp, 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel { Column(Modifier.fillMaxWidth().padding(20.dp, 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val ring = if (on) Color(0xFF22A55B) else MaterialTheme.colorScheme.primary
            // 一个大按钮：点一下开启，再点一下断开
            Box(Modifier.size(148.dp).background(ring.copy(alpha = 0.13f), androidx.compose.foundation.shape.CircleShape), Alignment.Center) {
                Box(Modifier.size(116.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(if (on) listOf(Color(0xFF35C172), Color(0xFF158A48)) else LocalGrad.current)).clickable(enabled = !wait) { if (on) Pc.stop(c) else open() }, Alignment.Center) {
                    if (wait) CircularProgressIndicator(Modifier.size(38.dp), color = Color.White, strokeWidth = 3.dp) else Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(IcPower, null, Modifier.size(42.dp), tint = Color.White); Text(if (on) "断开" else "开启", Modifier.padding(top = 2.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) } } }
            Text(if (wait) "正在开启…" else if (on) "已开启，等电脑连接" else "还没开启", Modifier.padding(top = 16.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(Pc.error ?: if (on) "可以离开这个页面，连接会继续" else "点一下按钮，就能用电脑管理手机文件", Modifier.padding(top = 4.dp), fontSize = 13.sp, color = if (Pc.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        if (u != null) Panel {
            @Composable fun R(n: String, t: String, z: Int, space: Int) = Row(Modifier.fillMaxWidth().padding(20.dp, 13.dp, 12.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(n, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); SelectionContainer { Text(t, fontSize = z.sp, fontWeight = FontWeight.Bold, letterSpacing = space.sp, color = MaterialTheme.colorScheme.primary) } }; FilledTonalButton({ copy(t, n) }, contentPadding = PaddingValues(16.dp, 0.dp)) { Text("复制") } }
            R("网址", u, 19, 0); HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant); R("密码", Pc.pin, 32, 5) }
        Panel { Column(Modifier.padding(20.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { listOf("手机和电脑连同一个 Wi-Fi", "点上面的按钮开启", "在电脑浏览器里输入网址和密码").forEachIndexed { n, t -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { Text("${n + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }; Text(t, Modifier.padding(start = 12.dp), fontSize = 14.5.sp) } }
            Text("电脑不用装软件。删除的文件会先进回收站，每次开启都会换新密码。传输没有加密，请只在信得过的 Wi-Fi 上使用。", fontSize = 12.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    } }
}
