package com.dm.filemanager.ui

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private val Light = lightColorScheme(primary = Color(0xFF0E5A47), onPrimary = Color.White, primaryContainer = Color(0xFFCFE8DE), onPrimaryContainer = Color(0xFF06281E),
    secondaryContainer = Color(0xFFDCEBE4), onSecondaryContainer = Color(0xFF17201C), background = Color(0xFFF4F6F3), onBackground = Color(0xFF17201C),
    surface = Color(0xFFF4F6F3), onSurface = Color(0xFF17201C), surfaceVariant = Color(0xFFE3E9E4), onSurfaceVariant = Color(0xFF54615B), outlineVariant = Color(0xFFD3DBD5),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE3E9E4), surfaceContainerLow = Color.White)
private val Dark = darkColorScheme(primary = Color(0xFF7FD0B5), onPrimary = Color(0xFF06281E), primaryContainer = Color(0xFF1C4A3D), onPrimaryContainer = Color(0xFFCFE8DE),
    secondaryContainer = Color(0xFF23423A), onSecondaryContainer = Color(0xFFE6EBE7), background = Color(0xFF101412), onBackground = Color(0xFFE6EBE7),
    surface = Color(0xFF101412), onSurface = Color(0xFFE6EBE7), surfaceVariant = Color(0xFF2D3632), onSurfaceVariant = Color(0xFFA5B3AC), outlineVariant = Color(0xFF2D3632),
    surfaceContainer = Color(0xFF1A201D), surfaceContainerHigh = Color(0xFF1F2623), surfaceContainerHighest = Color(0xFF2D3632), surfaceContainerLow = Color(0xFF1A201D))

@Composable fun DMTheme(content: @Composable () -> Unit) = MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, content = content)

private fun icon(d: String) = ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()
val IcFolder = icon("M10,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8l-2,-2z")
val IcGrid = icon("M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z")
val IcRows = icon("M3,5h18v2H3zM3,11h18v2H3zM3,17h18v2H3z")
val IcSort = icon("M3,18h6v-2H3v2zM3,6v2h18V6H3zM3,13h12v-2H3v2z")
val IcPc = icon("M20,18c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2H4C2.9,4 2,4.9 2,6v10c0,1.1 0.9,2 2,2H0v2h24v-2h-4zM4,6h16v10H4V6z")

val timeFmt get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
/** 用“内部存储/下载”这样的说法代替很长的系统路径 */
fun pretty(d: File): String { val r = Roots.of(d) ?: return d.path; return (if (r == Roots.list.first()) "内部存储" else r.name) + d.path.removePrefix(r.path) }
fun Kind.color() = when (this) {
    Kind.IMAGE -> Color(0xFF2E7D5B); Kind.VIDEO -> Color(0xFF7A4FA3); Kind.AUDIO -> Color(0xFFB4476B); Kind.DOC -> Color(0xFF2F6DA8)
    Kind.ARCHIVE -> Color(0xFF8A6414); Kind.APK -> Color(0xFF4C7A1E); Kind.OTHER -> Color(0xFF66716C)
}

/** 文件图标：文件夹用图标，图片视频用缩略图，其余用写着后缀的色块 */
@Composable fun FileIcon(f: File, dir: Boolean, s: Dp) {
    val kind = Kind.of(f.name)
    Box(Modifier.size(s).clip(RoundedCornerShape(8.dp)).background(if (dir) Color.Transparent else kind.color()), Alignment.Center) {
        if (dir) Icon(IcFolder, null, Modifier.size(s * 0.9f), tint = Color(0xFFD99A22))
        else {
            Text(f.extension.uppercase().take(4).ifEmpty { "文件" }, color = Color.White, fontSize = (s.value * 0.26f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (kind == Kind.IMAGE || kind == Kind.VIDEO) AsyncImage(ImageRequest.Builder(LocalContext.current).data(f).size(256).build(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable fun FileRow(f: File, selected: Boolean, dense: Boolean, showPath: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val dir = remember(f) { f.isDirectory }
    val info = remember(f, f.lastModified()) { (if (dir) "" else size(f.length()) + "  ") + (if (showPath) pretty(f.parentFile!!) else timeFmt.format(Date(f.lastModified()))) }
    Row(Modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = if (dense) 8.dp else 16.dp, vertical = if (dense) 7.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
        FileIcon(f, dir, if (dense) 32.dp else 42.dp)
        Spacer(Modifier.width(if (dense) 8.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, maxLines = if (dense) 2 else 1, overflow = TextOverflow.Ellipsis, fontSize = if (dense) 13.sp else 15.sp, lineHeight = if (dense) 16.sp else 20.sp)
            if (!dense) Text(info, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(IcCheck, "已选中", tint = MaterialTheme.colorScheme.primary)
    }
}
val IcCheck = icon("M9,16.2L4.8,12l-1.4,1.4L9,19 21,7l-1.4,-1.4L9,16.2z")

@Composable fun Page(title: String, vm: MainVM, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, body: @Composable () -> Unit) =
    Scaffold(topBar = { TopAppBar(title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 19.sp) },
        navigationIcon = { IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } }, actions = actions) }, bottomBar = bottom) { p -> Box(Modifier.padding(p).fillMaxSize()) { body() } }

@Composable fun Empty(t: String) = Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant) }

@Composable fun Ask(title: String, text: String, ok: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ onNo(); onYes() }) { Text(ok, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) } }, dismissButton = { TextButton(onNo) { Text("取消") } })

@Composable fun Input(title: String, init: String = "", label: String = "名称", ok: String = "确定", password: Boolean = false, allowEmpty: Boolean = false, check: (String) -> String? = { null }, onNo: () -> Unit, onCancel: () -> Unit = onNo, onYes: (String) -> Unit) {
    var v by remember { mutableStateOf(init) }
    val err = if (v.isEmpty()) null else check(v)
    AlertDialog(onDismissRequest = onCancel, title = { Text(title) }, text = {
        OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) }, isError = err != null, supportingText = err?.let { { Text(it) } },
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text))
    }, confirmButton = { TextButton({ onNo(); onYes(v) }, enabled = err == null && (allowEmpty || v.isNotBlank())) { Text(ok) } }, dismissButton = { TextButton(onCancel) { Text("取消") } })
}

fun uriOf(c: Context, f: File) = FileProvider.getUriForFile(c, "com.dm.filemanager.files", f)
fun mimeOf(f: File) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
fun share(c: Context, files: List<File>, vm: MainVM) {
    val l = files.filter { it.isFile }
    if (l.isEmpty()) { vm.message = "文件夹不能直接分享，请先压缩"; return }
    val i = if (l.size == 1) Intent(Intent.ACTION_SEND).setType(mimeOf(l[0])).putExtra(Intent.EXTRA_STREAM, uriOf(c, l[0]))
    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(l.map { uriOf(c, it) }))
    i.clipData = android.content.ClipData.newRawUri(null, uriOf(c, l[0])).apply { l.drop(1).forEach { addItem(android.content.ClipData.Item(uriOf(c, it))) } }
    c.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "分享"))
    if (l.size < files.size) vm.message = "已跳过文件夹，请先压缩再分享"
}
fun openOther(c: Context, f: File, vm: MainVM) = try {
    c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(c, f), mimeOf(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
} catch (e: Exception) { vm.message = "手机上没有能打开它的应用" }

fun openFile(c: Context, f: File, vm: MainVM, siblings: List<File> = listOf(f)) {
    val e = f.extension.lowercase()
    when {
        e == "pdf" -> vm.push(Screen.Pdf(f))
        Kind.of(f.name) == Kind.IMAGE -> { val l = siblings.filter { Kind.of(it.name) == Kind.IMAGE }.ifEmpty { listOf(f) }; vm.push(Screen.Images(l, l.indexOf(f).coerceAtLeast(0))) }
        Kind.of(f.name).let { it == Kind.VIDEO || it == Kind.AUDIO } -> vm.push(Screen.Media(f))
        Kind.of(f.name) == Kind.ARCHIVE -> if (e == "rar") { vm.message = "暂时不支持 RAR，试试用其他应用打开"; openOther(c, f, vm) } else vm.push(Screen.Zip(f))
        isText(f.name) -> vm.push(Screen.Text(f))
        else -> openOther(c, f, vm)
    }
}

/** 选中文件后的底部操作栏 */
@Composable fun Actions(vm: MainVM, files: List<File>, here: File?, otherPane: File?, clear: () -> Unit) {
    val c = LocalContext.current; var dlg by remember { mutableStateOf("") }; val close = { dlg = "" }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp)) {
            @Composable fun B(t: String, f: () -> Unit) = TextButton(f, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(t, color = if (t == "删除") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
            B("复制") { vm.clip = Clip(files.toList(), false); clear(); vm.message = "已复制，到目标文件夹点“粘贴”" }
            B("移动") { vm.clip = Clip(files.toList(), true); clear(); vm.message = "到目标文件夹点“粘贴”" }
            B("删除") { dlg = "del" }
            B(if (files.size == 1) "重命名" else "批量改名") { dlg = if (files.size == 1) "ren" else "batch" }
            B("分享") { share(c, files, vm) }
            B("压缩") { dlg = "zip" }
            if (otherPane != null) B("复制到另一栏") { dlg = "other" }
            if (files.size == 1) { if (files[0].isFile) B("用其他应用打开") { openOther(c, files[0], vm) } else B("收藏") { vm.toggleMark(files[0]); clear() } }
            if (files.size == 1) B("详情") { dlg = "info" }
        }
    }
    val fs = remember(dlg) { files.toList() }
    when (dlg) {
        "del" -> Ask("删除 ${fs.size} 项？", "会放进回收站，可以随时还原。", "删除", true, close) { vm.trash(fs, clear) }
        "ren" -> Input("重命名", fs[0].name, check = FileOps::nameError, onNo = close) { n -> vm.run("重命名", done = { _: File -> clear() }) { FileOps.rename(fs[0], n.trim()) } }
        "batch" -> Batch(vm, fs, close, clear)
        "zip" -> ZipDialog(vm, fs, here ?: fs[0].parentFile!!, close, clear)
        "other" -> Paste(vm, Clip(fs, false), otherPane!!, close)
        "info" -> Info(fs[0], close)
    }
}
@Composable fun Info(f: File, close: () -> Unit) {
    val s by produceState("正在计算…") { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (f.isFile) "${size(f.length())}（${f.length()} 字节）" else { var n = 0L; var k = 0; Search.walk(f, Progress()) { n += it.length(); k++ }; "${size(n)}，$k 个文件" } } }
    AlertDialog(onDismissRequest = close, title = { Text(f.name) }, text = { Text("位置：${pretty(f.parentFile!!)}\n大小：$s\n修改时间：${timeFmt.format(Date(f.lastModified()))}", lineHeight = 24.sp) }, confirmButton = { TextButton(close) { Text("关闭") } })
}
/** 粘贴前检查重名 */
@Composable fun Paste(vm: MainVM, c: Clip, dest: File, close: () -> Unit) {
    val n = remember { FileOps.conflicts(c.files, dest) }
    if (n.isEmpty()) { LaunchedEffect(Unit) { close(); vm.paste(c, dest, Conflict.KEEP_BOTH) }; return }
    AlertDialog(onDismissRequest = close, title = { Text("有 ${n.size} 个重名") }, text = { Column {
        Text(n.take(3).joinToString("\n") { it.name } + if (n.size > 3) "\n…" else "", color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.height(12.dp))
        listOf(Conflict.KEEP_BOTH to "两份都保留", Conflict.REPLACE to "替换（旧的放进回收站）", Conflict.SKIP to "跳过重名的").forEach { (k, t) -> TextButton({ close(); vm.paste(c, dest, k) }) { Text(t) } }
    } }, confirmButton = {}, dismissButton = { TextButton(close) { Text("取消") } })
}
@Composable private fun Batch(vm: MainVM, fs: List<File>, close: () -> Unit, clear: () -> Unit) {
    var num by remember { mutableStateOf(true) }; var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var st by remember { mutableStateOf("1") }
    val plan = FileOps.batchPlan(fs, a, st.toIntOrNull() ?: 1, a, b, num); val err = if (a.isEmpty()) null else FileOps.batchError(plan)
    AlertDialog(onDismissRequest = close, title = { Text("批量改名（${fs.size} 项）") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(num, { num = true }, { Text("加编号") }); FilterChip(!num, { num = false }, { Text("替换文字") }) }
        OutlinedTextField(a, { a = it }, label = { Text(if (num) "名称开头，如 旅行_" else "要替换的文字") }, singleLine = true)
        if (num) OutlinedTextField(st, { v -> st = v.filter { it.isDigit() }.take(6) }, label = { Text("从几开始") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        else OutlinedTextField(b, { b = it }, label = { Text("替换成（可留空）") }, singleLine = true)
        Text(err ?: plan.take(3).joinToString("\n") { "${it.first.name} → ${it.second}" }, fontSize = 13.sp, color = if (err != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    } }, confirmButton = { TextButton({ close(); vm.run("批量改名", done = { n: Int -> vm.message = "已改名 $n 项"; clear() }) { FileOps.batchRename(plan) } }, enabled = a.isNotEmpty() && err == null) { Text("改名") } }, dismissButton = { TextButton(close) { Text("取消") } })
}
@Composable private fun ZipDialog(vm: MainVM, fs: List<File>, dir: File, close: () -> Unit, clear: () -> Unit) {
    var n by remember { mutableStateOf((if (fs.size == 1) fs[0].nameWithoutExtension else dir.name).ifEmpty { "压缩包" }) }; var pw by remember { mutableStateOf("") }
    val err = FileOps.nameError(n)
    AlertDialog(onDismissRequest = close, title = { Text("压缩成 ZIP") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(n, { n = it }, label = { Text("名称") }, singleLine = true, isError = err != null)
        OutlinedTextField(pw, { pw = it }, label = { Text("密码（可不填）") }, singleLine = true)
        if (pw.isNotEmpty()) Text("请记好密码，忘记后无法找回。文件名仍然看得到。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } }, confirmButton = { TextButton({ close(); vm.run("正在压缩", done = { f: File -> vm.message = "已生成 ${f.name}"; clear() }) { p -> FileOps.unique(dir, "$n.zip").also { Archives.create(fs, it, pw, p) } } }, enabled = err == null) { Text("压缩") } }, dismissButton = { TextButton(close) { Text("取消") } })
}
