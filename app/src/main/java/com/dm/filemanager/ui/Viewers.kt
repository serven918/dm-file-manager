package com.dm.filemanager.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.material.icons.filled.MoreVert
import coil.compose.AsyncImage
import com.dm.filemanager.*
import com.dm.filemanager.R
import com.dm.filemanager.core.*
import kotlinx.coroutines.*
import java.io.File

@Composable fun Images(vm: MainVM, s: Screen.Images) {
    val st = rememberPagerState(s.index) { s.files.size }; var zoomed by remember { mutableStateOf(false) }; val c = LocalContext.current; val f = s.files[st.currentPage]
    val dark = LocalDark.current; val view = androidx.compose.ui.platform.LocalView.current
    // 黑底上用白色的状态栏、导航键；从这里打开别的页面时换回来
    val top = LocalTop.current
    DisposableEffect(top, dark) { val k = (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }; fun set(l: Boolean) { k?.isAppearanceLightStatusBars = l; k?.isAppearanceLightNavigationBars = l }; if (top) set(false); onDispose { set(!dark) } }
    var more by remember { mutableStateOf(false) }; fun carry(move: Boolean) { vm.clip = Clip(listOf(f), move); vm.openDir(vm.roots[0].second); vm.message = "打开要放的文件夹，点“粘贴”" }
    var bars by remember { mutableStateOf(true) }; var dlg by remember { mutableStateOf("") }; val scope = rememberCoroutineScope(); val strip = rememberLazyListState()
    LaunchedEffect(st.currentPage) { strip.animateScrollToItem((st.currentPage - 2).coerceAtLeast(0)) }
    if (dlg == "del") Ask("删除这张图片？", "会放进回收站，可以随时还原。", "删除", true, { dlg = "" }) { vm.trash(listOf(f)) { val rest = s.files - f; vm.stack.removeAt(vm.stack.lastIndex); if (rest.isNotEmpty()) vm.push(Screen.Images(rest, st.currentPage.coerceAtMost(rest.lastIndex))) } }
    if (dlg == "info") Info(f) { dlg = "" }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(st, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { i ->
            var k by remember { mutableFloatStateOf(1f) }; var o by remember { mutableStateOf(Offset.Zero) }
            LaunchedEffect(st.currentPage) { if (st.currentPage != i) { k = 1f; o = Offset.Zero } else zoomed = k > 1f }
            Box(Modifier.fillMaxSize().clipToBounds()
                .pointerInput(Unit) { detectTapGestures(onTap = { bars = !bars }, onDoubleTap = { if (k > 1f) { k = 1f; o = Offset.Zero } else k = 2.5f; zoomed = k > 1f }) }
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false)
                    do { val e = awaitPointerEvent()
                        if (e.changes.count { it.pressed } > 1 || k > 1f) {
                            k = (k * e.calculateZoom()).coerceIn(1f, 8f); val m = Offset(size.width * (k - 1) / 2, size.height * (k - 1) / 2); val n = o + e.calculatePan()
                            o = Offset(n.x.coerceIn(-m.x, m.x), n.y.coerceIn(-m.y, m.y)); zoomed = k > 1f; e.changes.forEach { if (it.positionChanged()) it.consume() }
                        } } while (e.changes.any { it.pressed }) } }) {
                var bad by remember { mutableStateOf(false) }
                AsyncImage(s.files[i], s.files[i].name, Modifier.fillMaxSize().graphicsLayer { scaleX = k; scaleY = k; translationX = o.x; translationY = o.y }, contentScale = ContentScale.Fit, onError = { bad = true })
                if (bad) Text("这张图片打不开", Modifier.align(Alignment.Center), color = Color.White)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3101114)).navigationBarsPadding())
        if (bars) {
            Row(Modifier.fillMaxWidth().background(Color(0xD9101114)).statusBarsPadding().padding(4.dp, 4.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.back() }) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White) }
                Column(Modifier.weight(1f)) { Text(f.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${st.currentPage + 1} / ${s.files.size}  ·  ${size(f.length())}", color = Color(0xCCFFFFFF), fontSize = 12.sp) } }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xD9101114)).navigationBarsPadding().padding(top = 10.dp, bottom = 4.dp)) {
                if (s.files.size > 1) LazyRow(state = strip, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { items(s.files.size) { i -> Preview(s.files[i], Modifier.size(if (i == st.currentPage) 54.dp else 44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).clickable { scope.launch { st.scrollToPage(i) } }, 20.dp) } }
                val see = vm.onlyView(f); val secret = vm.inVault(f)
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    @Composable fun B(t: String, i: androidx.compose.ui.graphics.vector.ImageVector, m: Modifier = Modifier.weight(1f), col: Color = Color.White, a: () -> Unit) = Column(m.clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).clickable(onClick = a).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(i, null, Modifier.size(24.dp), tint = col); Text(t, Modifier.padding(top = 4.dp), color = col, fontSize = 12.5.sp, maxLines = 1) }
                    if (secret) B("详情", IcInfo) { dlg = "info" } else {
                        B("分享", IcShare) { share(c, listOf(f), vm) }
                        if (!see) { B("复制", IcCopy) { carry(false) }; B("移动", IcMove) { carry(true) }; B("删除", IcSweep, col = Color(0xFFFF8A80)) { dlg = "del" } }
                        Box(Modifier.weight(1f)) { B("更多", androidx.compose.material.icons.Icons.Default.MoreVert, Modifier.fillMaxWidth()) { more = true }
                            DropdownMenu(more, { more = false }) { @Composable fun M(t: String, g: () -> Unit) = DropdownMenuItem({ Text(t) }, { more = false; g() })
                                M("快传") { vm.quickFiles = listOf(f); vm.push(Screen.Quick) }; M("打开方式") { openOther(c, f, vm) }; if (!see) M("放进私密文件夹") { vm.stack.removeAt(vm.stack.lastIndex); vm.toVault(listOf(f)) }; M("详情") { dlg = "info" } } } } } }
        }
    }
}

@Composable fun MediaPage(vm: MainVM, f: File) {
    val c = LocalContext.current; var err by remember { mutableStateOf(false) }
    val p = remember(f) { ExoPlayer.Builder(c).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).setHandleAudioBecomingNoisy(true).build().apply {
        addListener(object : Player.Listener { override fun onPlayerError(e: PlaybackException) { err = true } })
        setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(f))); prepare(); playWhenReady = true } }
    DisposableEffect(p) { onDispose { p.release() } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) p.pause() }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    Page(f.name, vm) {
        if (err) Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { Text("这种格式放不了"); TextButton({ openOther(c, f, vm) }) { Text("用其他应用打开") } }
        else AndroidView({ PlayerView(it).apply { player = p; keepScreenOn = true; setBackgroundColor(android.graphics.Color.BLACK); artworkDisplayMode = PlayerView.ARTWORK_DISPLAY_MODE_FIT; if (Kind.of(f.name) == Kind.AUDIO) { defaultArtwork = c.getDrawable(R.drawable.ic_music); controllerShowTimeoutMs = 0; controllerHideOnTouch = false; showController() } } }, Modifier.fillMaxSize())
    }
}

@Composable fun TextPage(vm: MainVM, f: File) {
    val limit = 1024 * 1024; var fs by androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(16f) }
    val r by scan(0, f) { f.inputStream().use { i -> val b = ByteArray(minOf(f.length(), limit.toLong()).toInt()); java.io.DataInputStream(i).readFully(b); Search.decode(b) } }
    val lock = vm.onlyView(f); val big = remember { f.length() > limit || lock }; var v by remember { mutableStateOf<String?>(null) }; var saved by remember { mutableStateOf("") }; var leave by remember { mutableStateOf(false) }
    val t = r?.getOrNull(); LaunchedEffect(t) { if (t != null && v == null) { v = t.first; saved = t.first } }
    val dirty = v != null && v != saved
    BackHandler(dirty && LocalTop.current) { leave = true }
    fun save(then: () -> Unit = {}) { val x = v!!; vm.run("正在保存", done = { _: Unit -> saved = x; vm.message = "已保存"; then() }) {
        // 先写到旁边的临时文件，成功后再换上，避免写到一半损坏原文件
        val tmp = FileOps.unique(f.parentFile!!, ".dm-save-${System.nanoTime()}")
        try { tmp.writeText(x, t!!.second); if (!tmp.renameTo(f)) throw java.io.IOException("保存失败") } finally { tmp.delete() } } }
    Scaffold(containerColor = Color.Transparent, topBar = { TopAppBar({ Text((if (dirty) "* " else "") + f.name, Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 19.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = { RoundBtn(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "返回", Modifier.padding(start = 8.dp, end = 4.dp)) { if (dirty) leave = true else vm.back() } }, actions = { TextButton({ fs = (fs - 2).coerceAtLeast(10f) }) { Text("A-", fontSize = 15.sp) }; TextButton({ fs = (fs + 2).coerceAtMost(32f) }) { Text("A+", fontSize = 18.sp) }; if (!big) Button({ save() }, Modifier.padding(end = 12.dp), enabled = dirty, contentPadding = PaddingValues(18.dp, 0.dp)) { Text("保存") } }) }) { p ->
        Column(Modifier.padding(p).fillMaxSize().imePadding()) {
            if (big) Text(if (lock) "这里只能看，要修改请先取出或拷出来" else "文件较大，只显示开头 1 MB，不能编辑", Modifier.padding(16.dp, 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            val style = TextStyle(MaterialTheme.colorScheme.onSurface, fs.sp, lineHeight = (fs * 1.6f).sp)
            when { r?.isFailure == true -> Empty("无法打开"); v == null -> Wait("正在打开…")
                big -> { val lines = remember(v) { v!!.lines() }; LazyColumn(Modifier.padding(horizontal = 16.dp)) { items(lines) { Text(it, style = style) } } }
                else -> BasicTextField(v!!, { v = it }, Modifier.fillMaxSize().padding(12.dp, 4.dp, 12.dp, 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding().padding(18.dp, 16.dp), textStyle = style, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)) }
        }
    }
    if (leave) AlertDialog({ leave = false }, title = { Text("要保存修改吗？") }, confirmButton = { TextButton({ leave = false; save { vm.back() } }) { Text("保存") } }, dismissButton = { TextButton({ leave = false; vm.back() }) { Text("不保存") } })
}

private class Pdf(f: File) : java.io.Closeable {
    private val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); private val r = try { PdfRenderer(fd) } catch (e: Throwable) { fd.close(); throw e }
    val count = r.pageCount; private var closed = false
    @Synchronized fun page(i: Int, w: Int): Bitmap? { if (closed) return null
        return r.openPage(i).use { p -> Bitmap.createBitmap(w, (w.toLong() * p.height / p.width).toInt().coerceIn(1, w * 4), Bitmap.Config.ARGB_8888).also { it.eraseColor(-1); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } }
    @Synchronized override fun close() { if (!closed) { closed = true; r.close(); fd.close() } }
}
@Composable fun PdfPage(vm: MainVM, f: File) {
    val r by scan(0, f) { Pdf(f) }; val c = LocalContext.current; val doc = r?.getOrNull(); DisposableEffect(doc) { onDispose { doc?.close() } }
    val st = rememberLazyListState(); var k by remember { mutableFloatStateOf(1f) }; val h = rememberScrollState()
    Page(f.name, vm, { if (doc != null) { Text("${st.firstVisibleItemIndex + 1}/${doc.count}", fontSize = 14.sp); TextButton({ k = if (k >= 3f) 1f else k + 1f }) { Text("${k.toInt()}倍") } } }) {
        when { r == null -> Wait("正在打开…")
            doc == null -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { Text("打不开这个 PDF，可能有密码或已损坏"); TextButton({ openOther(c, f, vm) }) { Text("用其他应用打开") } }
            else -> BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) { val w = maxWidth * k; val px = with(androidx.compose.ui.platform.LocalDensity.current) { w.roundToPx() }.coerceAtMost(3000)
                Box(Modifier.horizontalScroll(h)) { LazyColumn(Modifier.width(w).fillMaxHeight(), st, verticalArrangement = Arrangement.spacedBy(8.dp)) { items(doc.count) { i ->
                    val b by produceState<Bitmap?>(null, i, px) { value = withContext(Dispatchers.IO) { runCatching { doc.page(i, px) }.getOrNull() } }
                    b?.let { Image(it.asImageBitmap(), "第 ${i + 1} 页", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } ?: Box(Modifier.fillMaxWidth().aspectRatio(0.7f).background(Color.White)) } } } } }
    }
}

@Composable fun ZipPage(vm: MainVM, f: File) {
    val c = LocalContext.current; var pw by remember { mutableStateOf<String?>(null) }; var dir by remember { mutableStateOf("") }; val sel = remember { mutableStateListOf<String>() }
    val r by scan(0, f, pw) { Archives.list(f, pw, it) }; var after by remember { mutableStateOf<((String?) -> Unit)?>(null) }; var wrong by remember { mutableStateOf(false) }
    val need = r?.exceptionOrNull() as? NeedPassword
    val base = if (vm.onlyView(f)) File(vm.roots[0].second, "Download") else f.parentFile!! // 临时文件解压到下载里，不然会丢
    fun <T> job(title: String, done: (T) -> Unit, block: (Progress, String?) -> T) { fun go(p: String?) { vm.run(title, { e -> if (e is NeedPassword) { wrong = e.wrong; after = { go(it) }; true } else false }, done) { block(it, p) } }; go(pw) }
    BackHandler((dir.isNotEmpty() || sel.isNotEmpty()) && LocalTop.current) { if (sel.isNotEmpty()) sel.clear() else dir = dir.substringBeforeLast('/', "") }
    Page(if (sel.isEmpty()) f.name else "已选 ${sel.size} 项", vm, bottom = { if (r?.isSuccess == true) Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Button({
        val only = sel.toSet().ifEmpty { null }
        job("正在解压", { d: File -> sel.clear(); vm.message = "已解压到 ${d.name}" }) { p, k -> if (only == null) Archives.extractToFolder(f, base, k, p)
            else FileOps.unique(base, Archives.baseName(f)).also { d -> d.mkdirs(); try { Archives.extract(f, d, k, only, p) } catch (e: Exception) { FileOps.purge(d); throw e } } }
    }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp)) { Text(if (sel.isEmpty()) "全部解压" else "解压选中的 ${sel.size} 项") } } }) {
        val l = r?.getOrNull()
        when { r == null -> Wait("正在读取…"); need != null -> Empty("这个压缩包需要密码"); l == null -> Column { Box(Modifier.weight(1f)) { Empty(r?.exceptionOrNull()?.message ?: "打不开", IcZip) }; if (!vm.inVault(f)) OutlinedButton({ openOther(c, f, vm) }, Modifier.fillMaxWidth().padding(24.dp, 16.dp)) { Text("用其他应用打开") } }
            else -> { val here = remember(l, dir) { l.filter { it.path.substringBeforeLast('/', "") == dir }.sortedWith(compareByDescending<Archives.Entry> { it.dir }.thenBy { it.path }) }
                Column { Text("压缩包里的内容" + if (dir.isEmpty()) "" else " / $dir", Modifier.padding(16.dp, 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (here.isEmpty()) Empty("空的") else LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 20.dp)) { itemsIndexed(here, key = { _, x -> x.path }) { at, e -> val n = e.path.substringAfterLast('/'); val pick = { if (!sel.remove(e.path)) sel += e.path }
                        Row(Modifier.cardRow(at == 0, at == here.lastIndex, e.path in sel, 72.dp).combinedClickable(onLongClick = { pick() }) {
                            if (sel.isNotEmpty()) pick() else if (e.dir) dir = e.path
                            else job("正在打开", { x: File -> openFile(c, x, vm) }) { p, k -> val d = File(c.cacheDir, "zip"); if (d.exists()) FileOps.purge(d); d.mkdirs(); Archives.extract(f, d, k, setOf(e.path), p); File(d, e.path) }
                        }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { val fake = File(n)
                            FileIcon(fake, e.dir, 42.dp)
                            Column(Modifier.padding(start = 14.dp)) { Text(n, maxLines = 1, overflow = TextOverflow.Ellipsis); if (!e.dir && e.size >= 0) Text(size(e.size), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } } } } }
    }
    if (need != null) Input(if (need.wrong) "密码不对，再试一次" else "输入密码", label = "密码", password = true, onNo = {}, onCancel = { vm.back() }) { pw = it }
    after?.let { a -> Input(if (wrong) "密码不对，再试一次" else "输入密码", label = "密码", password = true, onNo = { after = null }) { a(it) } }
}
