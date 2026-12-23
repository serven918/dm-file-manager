package com.dm.filemanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Pc
import java.io.File

val LocalTop = staticCompositionLocalOf { true }
@Composable fun DMApp(vm: MainVM, ask: () -> Unit) = DMTheme(vm.style) {
    val bar = remember { SnackbarHostState() }
    // 私密文件夹打开时不让截屏，最近任务里也看不到内容
    val act = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity; val inside = Screen.Vault in vm.stack; val secret = vm.vaultKey != null && inside
    LaunchedEffect(inside) { if (!inside) vm.lockVault() } // 退出私密文件夹就锁上
    LaunchedEffect(secret) { act?.window?.let { if (secret) it.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else it.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) } }
    LaunchedEffect(vm.message) { vm.message?.let { vm.message = null; bar.showSnackbar(it) } }
    LaunchedEffect(Pc.changes) { if (Pc.changes > 0) vm.refresh() }
    Surface(Modifier.fillMaxSize()) { Box(Modifier.background(backdrop())) {
        if (!vm.granted) Welcome(ask) else {
            BackHandler(vm.stack.size > 1) { vm.back() }
            val focus = androidx.compose.ui.platform.LocalFocusManager.current; LaunchedEffect(vm.stack.size) { focus.clearFocus() }
            // 下面的页面留着不拆，只是不显示：返回时列表位置、搜索结果都和进去之前一样
            vm.stack.toList().forEachIndexed { k, s -> key(k, s) { val top = k == vm.stack.lastIndex
              CompositionLocalProvider(LocalTop provides top) { val show = remember { androidx.compose.animation.core.Animatable(if (k == 0) 1f else 0f) }; LaunchedEffect(Unit) { show.animateTo(1f, androidx.compose.animation.core.tween(190)) }
              Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.3f + 0.7f * show.value; translationX = (1f - show.value) * 56.dp.toPx() }.then(if (top) Modifier else Modifier.clearAndSetSemantics { }.layout { m, x -> val p = m.measure(x); layout(p.width, p.height) {} })) {
                when (s) {
                    Screen.Home -> Home(vm); Screen.Browser -> Browser(vm); is Screen.Find -> Find(vm, s); Screen.Duplicates -> Duplicates(vm)
                    Screen.Space -> Space(vm); Screen.Junk -> JunkPage(vm); Screen.Apps -> AppsPage(vm); Screen.Trash -> TrashPage(vm); Screen.Pc -> PcPage(vm); Screen.Quick -> QuickPage(vm); Screen.Recent -> RecentPage(vm); Screen.Marks -> MarksPage(vm); Screen.AppDirs -> AppDirsPage(vm); Screen.Vault -> VaultPage(vm); Screen.Photos -> PhotosPage(vm); Screen.Tidy -> TidyPage(vm); Screen.Kit -> KitPage(vm); Screen.Backup -> BackupPage(vm); Screen.Settings -> SettingsPage(vm); is Screen.Locked -> LockedPage(vm, s); is Screen.AppDir -> AppDirPage(vm, s); Screen.About -> AboutPage(vm); Screen.MyApps -> MyAppsPage(vm); is Screen.Help -> HelpPage(vm, s.page)
                    is Screen.Zip -> ZipPage(vm, s.file); is Screen.Images -> Images(vm, s); is Screen.Media -> MediaPage(vm, s.file); is Screen.Text -> TextPage(vm, s.file); is Screen.Pdf -> PdfPage(vm, s.file)
                }
            } } } }
        }
        if (vm.granted) { QuickCards(vm); UpdateDialog(vm) }
        SnackbarHost(bar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp)) { Snackbar(it, Modifier.padding(horizontal = 8.dp), shape = RoundedCornerShape(18.dp), containerColor = Color(0xF2272B33), contentColor = Color.White) }
        vm.job?.let { j -> AlertDialog(onDismissRequest = {}, title = { Text(j.title, fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(38.dp), strokeWidth = 4.dp); Text(j.text.ifEmpty { "请稍等…" }, Modifier.padding(start = 18.dp), lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
            confirmButton = { TextButton({ j.cancelled = true }) { Text("取消") } }) }
    } }
}
@Composable private fun Welcome(ask: () -> Unit) = Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    AppIcon(92.dp); Text("DM文件管理器", Modifier.padding(top = 18.dp), fontSize = 27.sp, fontWeight = FontWeight.Bold); Text("免费，没有广告", Modifier.padding(top = 4.dp, bottom = 26.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Panel { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(Triple(IcFolder, Color(0xFFE8A317), "管理文件" to "整理、搜索、解压、看图看视频"), Triple(IcSwap, Color(0xFF6B5CE0), "快传和电脑连接" to "手机电脑互传，不走流量"), Triple(IcLock, Color(0xFF0F9D85), "文件不会上传" to "只在你的手机上处理")).forEach { (i, col, t) -> Row(verticalAlignment = Alignment.CenterVertically) { Circle(i, col, 44.dp); Column(Modifier.padding(start = 14.dp)) { Text(t.first, fontWeight = FontWeight.SemiBold); Text(t.second, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } } }
    Text("需要打开“所有文件访问权限”，才能显示手机里的文件。", Modifier.padding(top = 24.dp, bottom = 12.dp), fontSize = 13.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button(ask, Modifier.fillMaxWidth().height(52.dp)) { Text("去打开权限", fontSize = 16.sp) }
}
@Composable private fun Home(vm: MainVM) {
    val c = LocalContext.current; val main = vm.roots[0].second; val grad = Brush.linearGradient(LocalGrad.current)
    // 内容停在系统导航栏上面，不会被挡住，也不会盖住它
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding(), contentPadding = PaddingValues(14.dp, 10.dp, 14.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(38.dp); Column(Modifier.weight(1f).padding(start = 11.dp)) { Text("DM文件管理器", fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text("v" + BuildConfig.VERSION_NAME, fontSize = 11.5.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            RoundBtn(IcSwap, "快传", tint = MaterialTheme.colorScheme.primary) { vm.push(Screen.Quick) }
            RoundBtn(IcApps, "我的软件", Modifier.padding(start = 8.dp)) { vm.push(Screen.MyApps) }
            Box { RoundBtn(Icons.Outlined.Info, "关于", Modifier.padding(start = 8.dp)) { vm.push(Screen.About) }; if (vm.update != null) Badge(Modifier.align(Alignment.TopEnd).padding(3.dp)) } } }
        item { Row(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(raised()).clickable { vm.push(Screen.Find(null, null)) }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, "搜索", tint = MaterialTheme.colorScheme.onSurfaceVariant); Text("搜索文件名、类型或内容", Modifier.padding(start = 12.dp), fontSize = 14.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        items(vm.roots) { (name, d) -> val v = remember(vm.version, d) { d.totalSpace to d.freeSpace }; val used = if (v.first > 0) 1f - v.second.toFloat() / v.first else 0f
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(grad).drawBehind { drawCircle(Color(0x14FFFFFF), size.height * 0.75f, androidx.compose.ui.geometry.Offset(size.width * 0.98f, size.height * 0.05f)); drawCircle(Color(0x0FFFFFFF), size.height * 0.6f, androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 1.15f)) }.clickable { vm.openDir(d) }.padding(20.dp, 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(name, color = Color.White, fontSize = 15.sp); Text("还剩 " + size(v.second), Modifier.padding(top = 2.dp), color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold); Text("已用 ${size(v.first - v.second)}，共 ${size(v.first)}", color = Color(0xE6FFFFFF), fontSize = 12.5.sp) }
                    Box(contentAlignment = Alignment.Center) { CircularProgressIndicator({ used }, Modifier.size(70.dp), color = Color.White, trackColor = Color(0x40FFFFFF), strokeWidth = 7.dp, gapSize = 0.dp); Text("${(used * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) } }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("浏览文件" to { vm.openDir(d) }, "空间分析" to { vm.push(Screen.Space) }, "清理" to { vm.push(Screen.Junk) }).forEach { (t, f) -> Text(t, Modifier.clip(CircleShape).background(Color(0x33FFFFFF)).clickable(onClick = f).padding(15.dp, 7.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) } }
            } }
        item { Panel { FlowRow(Modifier.padding(6.dp, 12.dp), maxItemsInEachRow = 4, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            @Composable fun K(t: String, i: ImageVector?, col: Color, f: () -> Unit) = Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClick = f).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Circle(i, col, 48.dp, "APK"); Text(t, Modifier.padding(top = 7.dp), fontSize = 13.sp, maxLines = 1) }
            K("下载", IcDown, Color(0xFF0F9D85)) { val d = File(main, "Download"); if (d.isDirectory) vm.openDir(d) else vm.message = "还没有下载文件夹" }
            listOf(Kind.IMAGE, Kind.VIDEO, Kind.AUDIO, Kind.DOC, Kind.ARCHIVE, Kind.APK).forEach { k -> K(k.label, if (k == Kind.DOC) IcDoc else k.glyph(), k.color()) { vm.push(Screen.Find(k, null)) } }
            K("收藏", Icons.Default.Star, Color(0xFFE8A317)) { vm.push(Screen.Marks) }
        } } }
        if (vm.recent.isNotEmpty()) item { Panel {
            Row(Modifier.fillMaxWidth().clickable { vm.push(Screen.Recent) }.padding(18.dp, 14.dp, 16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Text("最近文件", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("全部 ›", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
            LazyRow(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { val l = vm.recent.take(12); items(l, key = { it.path }) { f -> Tile(f, false, Modifier.size(92.dp), { openFile(c, f, vm, l) }) { vm.push(Screen.Recent) } } }
        } }
        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Head("工具")
            @Composable fun T(i: ImageVector, col: Color, t: String, s: String, to: Screen, m: Modifier) = Column(m.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { vm.push(to) }.padding(16.dp, 15.dp)) { Circle(i, col, 42.dp); Text(t, Modifier.padding(top = 11.dp), fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); Text(s, Modifier.padding(top = 1.dp), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { T(IcPc, Color(0xFF2E86C9), "电脑连接", if (Pc.url != null) "已开启" else "用电脑管理手机", Screen.Pc, Modifier.weight(1f)); T(IcLock, Color(0xFF3F51B5), "私密文件夹", "密码或指纹打开", Screen.Vault, Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { T(IcCloud, Color(0xFF2F9E44), "照片备份", "备份到电脑、U 盘", Screen.Backup, Modifier.weight(1f)); T(Icons.Default.Build, Color(0xFF7A5AE0), "图片工具", "合成 PDF、压缩", Screen.Kit, Modifier.weight(1f)) }
            @Composable fun G(h: String, l: List<Triple<ImageVector, Color, Pair<String, Screen>>>) = Panel { Text(h, Modifier.padding(18.dp, 14.dp, 18.dp, 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold); Row(Modifier.padding(6.dp, 0.dp, 6.dp, 10.dp)) { l.forEach { (i, col, x) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { vm.push(x.second) }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Soft(i, col); Text(x.first, Modifier.padding(top = 7.dp), fontSize = 13.sp, maxLines = 1) } } } }
            G("清理空间", listOf(Triple(IcImage, Color(0xFFE0457B), "照片清理" to Screen.Photos), Triple(IcSweep, Color(0xFF0F9D85), "垃圾清理" to Screen.Junk), Triple(IcCopy, Color(0xFFD9822B), "重复文件" to Screen.Duplicates), Triple(IcPie, Color(0xFF8B4FD6), "空间分析" to Screen.Space)))
            G("文件和应用", listOf(Triple(IcDown, Color(0xFF0E8FB3), "整理下载" to Screen.Tidy), Triple(IcFolder, Color(0xFFE8A317), "应用文件夹" to Screen.AppDirs), Triple(IcApps, Color(0xFF5E9E12), "应用管理" to Screen.Apps), Triple(Icons.Default.Delete, Color(0xFF6B7684), "回收站" to Screen.Trash)))
        } }
    }
}
@Composable fun RecentPage(vm: MainVM) { val c = LocalContext.current; val sel = remember { mutableStateListOf<File>() }; val l = vm.recent; LaunchedEffect(l) { sel.removeAll { it !in l } }
    Page(if (sel.isEmpty()) "最近文件" else "已选 ${sel.size} 项", vm, bottom = { if (sel.isNotEmpty()) Actions(vm, sel, null, null) { sel.clear() } }) { fun t(f: File) { if (!sel.remove(f)) sel += f }
        if (l.isEmpty()) Empty("没有最近的文件") else PhotoWall(l, sel, { if (sel.isNotEmpty()) t(it) else openFile(c, it, vm, l) }, ::t) } }
@Composable fun MarksPage(vm: MainVM) = Page("收藏", vm) { if (vm.marks.isEmpty()) Empty("还没有收藏。长按文件夹，点“收藏”就会出现在这里。") else LazyColumn(contentPadding = PaddingValues(12.dp)) { item { Panel { vm.marks.toList().forEach { m ->
    Row(Modifier.fillMaxWidth().clickable { if (m.isDirectory) vm.openDir(m) else vm.message = "这个文件夹已经不在了" }.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { FileIcon(m, true, 42.dp); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(m.name, maxLines = 1); Text(pretty(m), fontSize = 12.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton({ vm.toggleMark(m) }) { Icon(Icons.Default.Close, "取消收藏") } } } } } } }

@Composable fun Head(t: String) = Text(t, Modifier.padding(start = 14.dp, top = 10.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable private fun Browser(vm: MainVM) {
    val pane = vm.panes[vm.active]; val t = pane.tab; var menu by remember { mutableStateOf("") }; var dlg by remember { mutableStateOf("") }
    Scaffold(containerColor = Color.Transparent, topBar = { Column(Modifier.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t.selected.isEmpty()) {
                RoundBtn(Icons.Default.Home, "首页") { while (vm.stack.last() != Screen.Home) vm.stack.removeAt(vm.stack.lastIndex) }
                Text(vm.roots.firstOrNull { it.second == t.dir }?.first ?: t.dir.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.clip(CircleShape).background(raised()).height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.push(Screen.Find(null, t.dir)) }) { Icon(Icons.Default.Search, "搜索") }
                IconButton({ vm.toggleGrid() }) { Icon(if (vm.grid) IcRows else IcGrid, if (vm.grid) "列表显示" else "网格显示", Modifier.size(if (vm.grid) 24.dp else 19.dp)) }
                Box { IconButton({ menu = "sort" }) { Icon(IcSort, "排序") }
                    DropdownMenu(menu == "sort", { menu = "" }) { SortBy.entries.forEach { s -> DropdownMenuItem({ Text(s.label + if (vm.sort == s) (if (vm.desc) "  ↓" else "  ↑") else "") }, { vm.sortBy(s); menu = "" }) } } }
                Box { IconButton({ menu = "more" }) { Icon(Icons.Default.MoreVert, "更多") }
                    DropdownMenu(menu == "more", { menu = "" }) {
                        @Composable fun M(x: String, f: () -> Unit) = DropdownMenuItem({ Text(x) }, { menu = ""; f() })
                        M("新建文件夹") { dlg = "dir" }; M("新建文本文件") { dlg = "file" }
                        M(if (vm.dual) "关闭双栏" else "双栏显示") { vm.toggleDual() }; M("新建标签页") { vm.newTab(pane) }
                        M(if (t.dir in vm.marks) "取消收藏" else "收藏这个文件夹") { vm.toggleMark(t.dir) }; M(if (vm.hidden) "不显示隐藏文件" else "显示隐藏文件") { vm.toggleHidden() }; M("刷新") { vm.refresh() }
                    } } }
            } else {
                RoundBtn(Icons.Default.Close, "取消选择") { t.selected.clear() }
                Text("已选 ${t.selected.size} 项", Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton({ if (t.selected.size == t.files.size) t.selected.clear() else { t.selected.clear(); t.selected.addAll(t.files) } }) { Text("全选") }
            }
        } } },
        bottomBar = {
            if (t.selected.isNotEmpty()) Actions(vm, t.selected, t.dir, if (vm.dual) vm.panes[1 - vm.active].tab.dir else null) { t.selected.clear() }
            else vm.clip?.let { c -> Surface(color = MaterialTheme.colorScheme.primaryContainer) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${if (c.move) "移动" else "复制"} ${c.files.size} 项", Modifier.weight(1f)); TextButton({ vm.clip = null }) { Text("取消") }; Button({ dlg = "paste" }) { Text("粘贴") } } } }
        }) { p ->
        Row(Modifier.padding(p).fillMaxSize()) {
            PaneView(vm, 0, Modifier.weight(1f))
            if (vm.dual) { VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant); PaneView(vm, 1, Modifier.weight(1.12f)) }
        }
    }
    when (dlg) {
        "dir", "file" -> { val d = dlg == "dir"; Input(if (d) "新建文件夹" else "新建文本文件", if (d) "" else "新文件.txt", check = FileOps::nameError, onNo = { dlg = "" }) { n -> vm.run<File>("新建") { FileOps.create(t.dir, n.trim(), d) } } }
        "paste" -> vm.clip?.let { Paste(vm, it, t.dir) { dlg = "" } }
    }
}

@Composable private fun PaneView(vm: MainVM, i: Int, m: Modifier) {
    val pane = vm.panes[i]; val t = pane.tab; val c = LocalContext.current; val on = !vm.dual || vm.active == i
    Column(m.fillMaxHeight()) {
        if (pane.tabs.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
            pane.tabs.forEachIndexed { k, x -> FilterChip(k == pane.index, { vm.active = i; pane.index = k }, { Text((vm.roots.firstOrNull { it.second == x.dir }?.first ?: x.dir.name).take(10)) }, Modifier.padding(horizontal = 3.dp),
                trailing = { Icon(Icons.Default.Close, "关闭标签页", Modifier.padding(start = 6.dp).size(18.dp).clip(CircleShape).clickable { vm.closeTab(pane, k) }) }) }
        }
        Crumbs(vm, t, on) { vm.active = i; vm.go(t, it) }
        val right = vm.panes[1].tab.dir
        fun click(f: File) {
            if (t.selected.isNotEmpty()) { vm.active = i; if (!t.selected.remove(f)) t.selected += f }
            else if (f.isDirectory) { if (vm.dual && i == 0) vm.pickLeft(f) else { vm.active = i; vm.go(t, f) } } else { vm.active = i; openFile(c, f, vm, t.files) } }
        fun long(f: File) { if (vm.active != i) vm.panes[vm.active].tab.selected.clear(); vm.active = i; if (!t.selected.remove(f)) t.selected += f }
        val dense = vm.dual; val dir = t.dir; val sel = t.selected
        when {
            vm.dual && i == 1 && right == vm.panes[0].tab.dir -> Column(Modifier.fillMaxSize().padding(18.dp), Arrangement.Center, Alignment.CenterHorizontally) { Image(FolderArt, null, Modifier.size(56.dp)); Text("点左边的文件夹\n这里显示里面的内容", Modifier.padding(top = 10.dp), fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            t.error != null -> Empty(t.error!!)
            t.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            t.files.isEmpty() -> Box(Modifier.fillMaxSize().clickable { vm.active = i }) { Empty("这个文件夹是空的") }
            vm.grid -> key(t, dir) { val p = t.spots[dir.path]; val st = remember { LazyGridState(p?.first ?: 0, p?.second ?: 0) }; LaunchedEffect(t.focus, t.files) { val k = t.files.indexOf(t.focus); if (k >= 0) st.scrollToItem((k - 2).coerceAtLeast(0)) }; KeepVisible(st, sel.isNotEmpty(), sel.lastOrNull()?.path)
                DisposableEffect(Unit) { onDispose { t.spots[dir.path] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset } }
                LazyVerticalGrid(GridCells.Adaptive(if (dense) 78.dp else 104.dp), Modifier.fillMaxSize(), st, contentPadding = PaddingValues(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { items(t.files, key = { it.path }) { f ->
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(if (f in sel || f == t.focus || (vm.dual && i == 0 && Roots.inside(right, f))) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer).combinedClickable(onLongClick = { long(f) }) { click(f) }.padding(8.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        FileIcon(f, remember(f) { f.isDirectory }, if (dense) 52.dp else 80.dp); Text(f.name, Modifier.padding(top = 6.dp), maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center) }
                } } }
            else -> key(t, dir) { val p = t.spots[dir.path]; val st = remember { LazyListState(p?.first ?: 0, p?.second ?: 0) }; LaunchedEffect(t.focus, t.files) { val k = t.files.indexOf(t.focus); if (k >= 0) st.scrollToItem((k - 2).coerceAtLeast(0)) }; KeepVisible(st, sel.isNotEmpty(), sel.lastOrNull()?.path); val n = t.files.lastIndex
                DisposableEffect(Unit) { onDispose { t.spots[dir.path] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset } }
                LazyColumn(Modifier.fillMaxSize(), st, contentPadding = PaddingValues(if (dense) 6.dp else 12.dp, 4.dp, if (dense) 6.dp else 12.dp, 16.dp)) { itemsIndexed(t.files, key = { _, f -> f.path }) { k, f -> FileRow(f, f in sel, dense, false, { click(f) }, edge = (if (k == 0) 1 else 0) + (if (k == n) 2 else 0), mark = f == t.focus || (vm.dual && i == 0 && right != dir && Roots.inside(right, f))) { long(f) } } } }
        }
    }
}
@Composable private fun Crumbs(vm: MainVM, t: Tab, on: Boolean, go: (File) -> Unit) {
    val (rn, r) = vm.roots.filter { Roots.inside(t.dir, it.second) }.maxByOrNull { it.second.path.length } ?: return
    val parts = generateSequence(t.dir) { if (it == r) null else it.parentFile }.toList().reversed(); val st = rememberScrollState()
    LaunchedEffect(t.dir, st.maxValue) { st.scrollTo(st.maxValue) }
    // 在最外层时，路径和标题一样，改成显示有多少东西
    if (parts.size == 1 && !vm.dual) { val n = remember(t.files) { t.files.count { it.isDirectory } }; if (t.files.isNotEmpty()) Text("$n 个文件夹，${t.files.size - n} 个文件", Modifier.padding(20.dp, 4.dp, 20.dp, 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    Row(Modifier.fillMaxWidth().background(if (on && vm.dual) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).horizontalScroll(st).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, d -> if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (d == r) rn else d.name, Modifier.clickable { go(d) }.padding(8.dp, 9.dp), fontSize = 13.sp, maxLines = 1, color = if (i == parts.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary) }
    }
}
