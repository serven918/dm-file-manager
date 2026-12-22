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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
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
@Composable fun <T> scan(vararg keys: Any?, block: (Progress) -> T): State<Result<T>?> = produceState<Result<T>?>(null, *keys) {
    value = null
    val ctx = currentCoroutineContext()
    val r = withContext(Dispatchers.IO) { runCatching { block(Progress({ !ctx.isActive })) } }
    value = r
}
@Composable fun Wait(t: String) = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { CircularProgressIndicator(); Text(t, Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }

private class Query(val name: String, val kind: Kind?, val content: String)
@Composable fun Find(vm: MainVM, s: Screen.Find) {
    val c = LocalContext.current
    var name by remember { mutableStateOf("") }; var content by remember { mutableStateOf("") }; var kind by remember { mutableStateOf(s.kind) }
    var q by remember { mutableStateOf(if (s.kind != null) Query("", s.kind, "") else null) }
    val hits = remember { mutableStateListOf<File>() }; val sel = remember { mutableStateListOf<File>() }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(q, vm.version) {
        val x = q ?: return@LaunchedEffect; busy = true; sel.clear()
        val ctx = currentCoroutineContext()
        val l = withContext(Dispatchers.IO) { val out = ArrayList<File>(); runCatching { Search.find(s.dir?.let(::listOf) ?: vm.roots.map { it.second }, x.name, x.kind, x.content, Progress({ !ctx.isActive })) { out += it } }
            FileOps.sorted(out, SortBy.TIME, true) }
        hits.clear(); hits.addAll(l); busy = false
    }
    val go = { if (name.isNotBlank() || content.isNotBlank() || kind != null) q = Query(name.trim(), kind, content.trim()) }
    Page(if (sel.isNotEmpty()) "已选 ${sel.size} 项" else s.kind?.label ?: s.dir?.let { "在“${it.name}”里搜索" } ?: "搜索", vm,
        { if (hits.isNotEmpty()) TextButton({ if (sel.size == hits.size) sel.clear() else { sel.clear(); sel.addAll(hits) } }) { Text("全选") } },
        { if (sel.isNotEmpty()) Actions(vm, sel, null, null) { sel.clear() } }) {
        Column {
            if (s.kind == null) Column(Modifier.padding(horizontal = 16.dp)) {
                val ka = KeyboardActions(onSearch = { go() }); val ko = KeyboardOptions(imeAction = ImeAction.Search)
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("文件名包含") }, singleLine = true, keyboardOptions = ko, keyboardActions = ka)
                OutlinedTextField(content, { content = it }, Modifier.fillMaxWidth(), label = { Text("文字内容包含（只搜文本文件）") }, singleLine = true, keyboardOptions = ko, keyboardActions = ka)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(kind == null, { kind = null }, { Text("全部") }); Kind.entries.filter { it != Kind.OTHER }.forEach { k -> FilterChip(kind == k, { kind = k }, { Text(k.label) }) } }
                Button({ go() }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() || content.isNotBlank() || kind != null) { Text("搜索") }
            }
            when { busy -> Wait("正在查找…"); q == null -> {}; hits.isEmpty() -> Empty("没有找到")
                else -> { Text("${hits.size} 项", Modifier.padding(16.dp, 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn { items(hits, key = { it.path }) { f -> FileRow(f, f in sel, false, true, { if (sel.isNotEmpty()) { if (!sel.remove(f)) sel += f } else if (f.isDirectory) vm.openDir(f) else openFile(c, f, vm, hits.toList()) }) { if (!sel.remove(f)) sel += f } } } } }
        }
    }
}

@Composable fun Duplicates(vm: MainVM) {
    val r by scan(vm.version) { p -> Search.duplicates(vm.roots.map { it.second }, p) }; val sel = remember { mutableStateListOf<File>() }; var ask by remember { mutableStateOf(false) }
    LaunchedEffect(r) { sel.clear() }
    val groups = r?.getOrNull()
    // 每组至少留一份，防止全删
    val whole = groups.orEmpty().any { g -> g.all { it in sel } }
    Page("重复文件", vm, bottom = { if (sel.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (whole) "每组至少要留一份" else "已选 ${sel.size} 个，${size(sel.sumOf { it.length() })}", Modifier.weight(1f)); Button({ ask = true }, enabled = !whole) { Text("删除") } } } }) {
        when { r == null -> Wait("正在比对文件内容，文件多时要等一会儿"); r!!.isFailure -> Empty(r!!.exceptionOrNull()?.message ?: "扫描失败"); groups!!.isEmpty() -> Empty("没有重复的文件")
            else -> LazyColumn {
                item { TextButton({ sel.clear(); groups.forEach { sel.addAll(it.drop(1)) } }, Modifier.padding(horizontal = 8.dp)) { Text("每组只留最早的一份") } }
                groups.forEach { g -> item { Text("${g.size} 份相同，每份 ${size(g[0].length())}", Modifier.padding(16.dp, 12.dp, 16.dp, 2.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(g, key = { it.path }) { f -> FileRow(f, f in sel, false, true, { if (!sel.remove(f)) sel += f }) {} } } } }
    }
    if (ask) Ask("删除 ${sel.size} 个重复文件？", "会放进回收站。清空回收站后才会腾出空间。", "删除", true, { ask = false }) { vm.trash(sel.toList()) }
}

@Composable fun Space(vm: MainVM) {
    var root by remember { mutableStateOf(vm.roots[0].second) }; val c = LocalContext.current; val sel = remember { mutableStateListOf<File>() }
    val r by scan(root, vm.version) { p -> Search.space(root, p) }
    Page(if (sel.isEmpty()) "空间分析" else "已选 ${sel.size} 项", vm, bottom = { if (sel.isNotEmpty()) Actions(vm, sel, null, null) { sel.clear() } }) {
        val s = r?.getOrNull()
        when { r == null -> Wait("正在统计…"); s == null -> Empty("扫描失败")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (vm.roots.size > 1) item { Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { vm.roots.forEach { (n, d) -> FilterChip(d == root, { root = d }, { Text(n) }) } } }
                val kinds = s.kinds.toList().sortedByDescending { it.second }; val total = kinds.sumOf { it.second }.coerceAtLeast(1)
                item { Column(Modifier.padding(16.dp, 8.dp)) { Text(size(total), fontSize = 30.sp, fontWeight = FontWeight.Bold); Text("你的文件一共占用，不含应用和系统", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(14.dp)) { kinds.filter { it.second * 100 >= total }.forEach { (k, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().padding(end = 2.dp).background(k.color(), RoundedCornerShape(3.dp))) } } } }
                items(kinds) { (k, n) -> Row(Modifier.padding(16.dp, 5.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(k.color(), RoundedCornerShape(3.dp))); Text(k.label, Modifier.weight(1f).padding(start = 10.dp)); Text(size(n)) } }
                item { Text("最大的文件夹", Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), fontWeight = FontWeight.SemiBold) }
                items(s.folders.take(10)) { (d, n) -> Row(Modifier.fillMaxWidth().clickable { vm.openDir(d) }.padding(16.dp, 9.dp)) { Text(d.name, Modifier.weight(1f), maxLines = 1); Text(size(n), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                item { Text("最大的文件", Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), fontWeight = FontWeight.SemiBold) }
                items(s.big, key = { it.path }) { f -> FileRow(f, f in sel, false, true, { if (sel.isNotEmpty()) { if (!sel.remove(f)) sel += f } else openFile(c, f, vm) }) { if (!sel.remove(f)) sel += f } }
            } }
    }
}

@Composable fun JunkPage(vm: MainVM) {
    val r by scan(vm.version) { p -> Search.junk(vm.roots.map { it.second }, p) }; val on = remember { mutableStateListOf<String>() }; var ask by remember { mutableStateOf(false) }; var open by remember { mutableStateOf("") }
    val l = r?.getOrNull(); LaunchedEffect(l) { on.clear(); l?.filter { it.safe }?.forEach { on += it.label } }
    val pick = l.orEmpty().filter { it.label in on }
    Page("垃圾清理", vm, bottom = { if (pick.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Button({ ask = true }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp)) { Text("清理 ${size(pick.sumOf { it.bytes })}") } } }) {
        when { l == null -> if (r == null) Wait("正在扫描…") else Empty("扫描失败"); l.isEmpty() -> Empty("很干净，没有需要清理的")
            else -> LazyColumn { l.forEach { j ->
                item(j.label) { Row(Modifier.fillMaxWidth().clickable { open = if (open == j.label) "" else j.label }.padding(8.dp, 8.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(j.label in on, { if (!on.remove(j.label)) on += j.label })
                    Column(Modifier.weight(1f)) { Text("${j.label}（${j.files.size}）"); Text(j.note + "，点开可查看", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Text(size(j.bytes)) } }
                if (open == j.label) items(j.files.take(200)) { Text(pretty(it), Modifier.padding(60.dp, 3.dp, 16.dp, 3.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } } }
    }
    if (ask) Ask("彻底删除这些文件？", pick.joinToString("、") { "${it.label} ${it.files.size} 项" } + "。\n会直接删除来腾出空间，不进回收站，无法还原。", "删除", true, { ask = false }) {
        vm.run("正在清理", done = { n: Int -> vm.message = "已清理 $n 项" }) { p -> var n = 0
            // 空文件夹再确认一次仍然是空的（File.delete 不会删除非空文件夹）
            pick.forEach { j -> j.files.forEach { p.say(it.name); if (it.delete()) n++ } }; n } }
}

@Composable fun TrashPage(vm: MainVM) {
    val r by scan(vm.version) { Trash.list() }; var one by remember { mutableStateOf<Trash.Item?>(null) }; var all by remember { mutableStateOf(false) }
    val l = r?.getOrNull()
    Page("回收站", vm, { if (!l.isNullOrEmpty()) TextButton({ all = true }) { Text("清空", color = MaterialTheme.colorScheme.error) } }) {
        when { l == null -> Wait("正在读取…"); l.isEmpty() -> Empty("回收站是空的")
            else -> LazyColumn { items(l, key = { it.id }) { i -> Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { FileIcon(i.file, i.file.isDirectory, 40.dp)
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
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("查找应用") }, singleLine = true)
        Text("“备份”会把安装包存到 DM备份 文件夹，不包含应用里的数据和聊天记录。", Modifier.padding(16.dp, 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn { items(l.filter { it.name.contains(q, true) || it.pkg.contains(q, true) }, key = { it.pkg }) { a -> Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            a.icon?.let { Image(it, null, Modifier.size(42.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(size(a.bytes), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton({ vm.run("正在备份", done = { f: File -> vm.message = "已保存到 DM备份/${f.name}" }) { p -> backup(a.info, a.name, vm.roots[0].second, p) } }) { Text("备份") }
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
    Page("电脑连接", vm) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        if (u == null) {
            Text("在电脑上管理手机文件", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("1. 手机和电脑连同一个 Wi-Fi\n2. 点下面的“开启”\n3. 在电脑浏览器里输入手机上显示的网址和密码\n\n电脑不用装软件。可以查看、上传、下载、重命名和删除文件，删除的文件会先进回收站。", Modifier.padding(top = 14.dp), lineHeight = 26.sp)
            Pc.error?.let { Text(it, Modifier.padding(top = 14.dp), color = MaterialTheme.colorScheme.error) }
            Button({ if (Build.VERSION.SDK_INT >= 33) perm.launch(android.Manifest.permission.POST_NOTIFICATIONS) else Pc.start(c) }, Modifier.fillMaxWidth().padding(top = 26.dp).height(50.dp)) { Text("开启") }
        } else {
            Text("在电脑浏览器里输入", color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer { Text(u, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            Text("密码", Modifier.padding(top = 26.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Pc.pin, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
            Text("可以离开这个页面，连接会继续。每次开启都会换新密码。", Modifier.padding(top = 20.dp), lineHeight = 24.sp)
            OutlinedButton({ Pc.stop(c) }, Modifier.fillMaxWidth().padding(top = 26.dp).height(50.dp)) { Text("断开", color = MaterialTheme.colorScheme.error) }
        }
        Text("传输没有加密，请只在家里或公司等信得过的 Wi-Fi 上使用。", Modifier.padding(top = 20.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } }
}
