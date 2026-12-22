package com.dm.filemanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Pc
import java.io.File

@Composable fun DMApp(vm: MainVM, ask: () -> Unit) = DMTheme {
    val bar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) { vm.message?.let { vm.message = null; bar.showSnackbar(it) } }
    LaunchedEffect(Pc.changes) { if (Pc.changes > 0) vm.refresh() }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Surface(Modifier.fillMaxSize()) { Box {
        if (!vm.granted) Welcome(ask) else {
            BackHandler(vm.stack.size > 1) { vm.back() }
            val s = vm.stack.last()
            holder.SaveableStateProvider("${vm.stack.size}-$s".hashCode()) {
                when (s) {
                    Screen.Home -> Home(vm); Screen.Browser -> Browser(vm); is Screen.Find -> Find(vm, s); Screen.Duplicates -> Duplicates(vm)
                    Screen.Space -> Space(vm); Screen.Junk -> JunkPage(vm); Screen.Apps -> AppsPage(vm); Screen.Trash -> TrashPage(vm); Screen.Pc -> PcPage(vm); Screen.About -> AboutPage(vm); Screen.MyApps -> MyAppsPage(vm); is Screen.Help -> HelpPage(vm, s.page)
                    is Screen.Zip -> ZipPage(vm, s.file); is Screen.Images -> Images(vm, s); is Screen.Media -> MediaPage(vm, s.file); is Screen.Text -> TextPage(vm, s.file); is Screen.Pdf -> PdfPage(vm, s.file)
                }
            }
        }
        SnackbarHost(bar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 60.dp))
        vm.job?.let { j -> AlertDialog(onDismissRequest = {}, title = { Text(j.title) }, text = { Column { LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(12.dp)); Text(j.text.ifEmpty { "请稍等…" }, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
            confirmButton = { TextButton({ j.cancelled = true }) { Text("取消") } }) }
    } }
}
@Composable private fun Welcome(ask: () -> Unit) = Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), Arrangement.Center) {
    Text("DM文件管理器", fontSize = 28.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp))
    Text("要显示和管理手机里的文件，需要你打开“所有文件访问权限”。\n\n文件只在你的手机上处理，不会上传到网络。", lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(28.dp)); Button(ask, Modifier.fillMaxWidth().height(50.dp)) { Text("去打开权限") }
}

@Composable private fun Home(vm: MainVM) = LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 40.dp)) {
    item { Row(verticalAlignment = Alignment.CenterVertically) {
        Text("DM文件管理器", Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold)
        IconButton({ vm.push(Screen.Find(null, null)) }) { Icon(Icons.Default.Search, "搜索") }
        IconButton({ vm.push(Screen.MyApps) }) { Icon(IcGrid, "我的软件", Modifier.size(21.dp)) }
        IconButton({ vm.push(Screen.About) }) { BadgedBox({ if (vm.update != null) Badge() }) { Icon(Icons.Outlined.Info, "关于") } } } ; Spacer(Modifier.height(10.dp)) }
    items(vm.roots) { (name, d) ->
        val v = remember(vm.version, d) { d.totalSpace to d.freeSpace }
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)).clickable { vm.openDir(d) }.padding(18.dp)) {
            Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer); Spacer(Modifier.height(10.dp))
            LinearProgressIndicator({ if (v.first > 0) 1f - v.second.toFloat() / v.first else 0f }, Modifier.fillMaxWidth().height(6.dp), trackColor = MaterialTheme.colorScheme.surface, drawStopIndicator = {}); Spacer(Modifier.height(8.dp))
            Text("还剩 ${size(v.second)}，共 ${size(v.first)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
    item { Head("分类"); FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kind.entries.filter { it != Kind.OTHER }.forEach { k -> Row(Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(10.dp)).clickable { vm.push(Screen.Find(k, null)) }.padding(12.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(k.color(), RoundedCornerShape(3.dp))); Spacer(Modifier.width(9.dp)); Text(k.label, fontSize = 15.sp, maxLines = 1) } }
    } }
    if (vm.marks.isNotEmpty()) { item { Head("收藏") }
        items(vm.marks.toList()) { m -> Row(Modifier.fillMaxWidth().clickable { if (m.isDirectory) vm.openDir(m) else vm.message = "这个文件夹已经不在了" }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Star, null, tint = Color(0xFFD99A22)); Text(m.name, Modifier.weight(1f).padding(horizontal = 14.dp), maxLines = 1); IconButton({ vm.toggleMark(m) }) { Icon(Icons.Default.Close, "取消收藏") } } } }
    item { Head("工具") }
    item { Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp))) {
        Tool(IcPc, "电脑连接", if (Pc.url != null) "已开启" else "在电脑浏览器里管理手机文件") { vm.push(Screen.Pc) }
        Tool(IcSort, "空间分析", "看看什么最占地方") { vm.push(Screen.Space) }
        Tool(Icons.Default.Refresh, "垃圾清理", "临时文件、缓存和空文件夹") { vm.push(Screen.Junk) }
        Tool(IcGrid, "重复文件", "找出内容完全相同的文件") { vm.push(Screen.Duplicates) }
        Tool(Icons.Default.Build, "应用管理", "卸载应用，备份安装包") { vm.push(Screen.Apps) }
        Tool(Icons.Default.Delete, "回收站", "还原或彻底删除") { vm.push(Screen.Trash) }
    } }
}
@Composable fun Head(t: String) = Text(t, Modifier.padding(top = 18.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
@Composable private fun Tool(i: ImageVector, t: String, s: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = f).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(i, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.padding(start = 16.dp)) { Text(t); Text(s, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }

@Composable private fun Browser(vm: MainVM) {
    val pane = vm.panes[vm.active]; val t = pane.tab; var menu by remember { mutableStateOf("") }; var dlg by remember { mutableStateOf("") }
    Scaffold(topBar = { Column(Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t.selected.isEmpty()) {
                IconButton({ while (vm.stack.last() != Screen.Home) vm.stack.removeAt(vm.stack.lastIndex) }) { Icon(Icons.Default.Home, "首页") }
                Text(vm.roots.firstOrNull { it.second == t.dir }?.first ?: t.dir.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                IconButton({ vm.push(Screen.Find(null, t.dir)) }) { Icon(Icons.Default.Search, "搜索") }
                Box { IconButton({ menu = "sort" }) { Icon(IcSort, "排序") }
                    DropdownMenu(menu == "sort", { menu = "" }) { SortBy.entries.forEach { s -> DropdownMenuItem({ Text(s.label + if (vm.sort == s) (if (vm.desc) "  ↓" else "  ↑") else "") }, { vm.sortBy(s); menu = "" }) } } }
                Box { IconButton({ menu = "more" }) { Icon(Icons.Default.MoreVert, "更多") }
                    DropdownMenu(menu == "more", { menu = "" }) {
                        @Composable fun M(x: String, f: () -> Unit) = DropdownMenuItem({ Text(x) }, { menu = ""; f() })
                        M("新建文件夹") { dlg = "dir" }; M("新建文本文件") { dlg = "file" }; M(if (vm.grid) "列表显示" else "网格显示") { vm.toggleGrid() }
                        M(if (vm.dual) "关闭双栏" else "双栏显示") { vm.toggleDual() }; M("新建标签页") { vm.newTab(pane) }
                        M(if (t.dir in vm.marks) "取消收藏" else "收藏这个文件夹") { vm.toggleMark(t.dir) }; M(if (vm.hidden) "不显示隐藏文件" else "显示隐藏文件") { vm.toggleHidden() }; M("刷新") { vm.refresh() }
                    } }
            } else {
                IconButton({ t.selected.clear() }) { Icon(Icons.Default.Close, "取消选择") }
                Text("已选 ${t.selected.size} 项", Modifier.weight(1f), fontSize = 18.sp)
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
            if (vm.dual) { VerticalDivider(); PaneView(vm, 1, Modifier.weight(1f)) }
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
            pane.tabs.forEachIndexed { k, x -> InputChip(k == pane.index, { vm.active = i; pane.index = k }, { Text((vm.roots.firstOrNull { it.second == x.dir }?.first ?: x.dir.name).take(10)) }, Modifier.padding(horizontal = 3.dp),
                trailingIcon = { Icon(Icons.Default.Close, "关闭标签页", Modifier.size(18.dp).clickable { vm.closeTab(pane, k) }) }) }
        }
        Crumbs(vm, t, on) { vm.active = i; vm.go(t, it) }
        fun click(f: File) { vm.active = i
            if (t.selected.isNotEmpty()) { if (!t.selected.remove(f)) t.selected += f } else if (f.isDirectory) vm.go(t, f) else openFile(c, f, vm, t.files) }
        fun long(f: File) { vm.active = i; if (!t.selected.remove(f)) t.selected += f }
        val dense = vm.dual
        when {
            t.error != null -> Empty(t.error!!)
            t.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            t.files.isEmpty() -> Box(Modifier.fillMaxSize().clickable { vm.active = i }) { Empty("这个文件夹是空的") }
            vm.grid -> key(t.dir) { LazyVerticalGrid(GridCells.Adaptive(if (dense) 78.dp else 104.dp), contentPadding = PaddingValues(8.dp)) { items(t.files, key = { it.path }) { f ->
                Column(Modifier.background(if (f in t.selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(10.dp)).combinedClickable(onLongClick = { long(f) }) { click(f) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    FileIcon(f, remember(f) { f.isDirectory }, if (dense) 54.dp else 80.dp); Text(f.name, Modifier.padding(top = 6.dp), maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center) }
            } } }
            else -> key(t.dir) { LazyColumn(Modifier.fillMaxSize()) { items(t.files, key = { it.path }) { f -> FileRow(f, f in t.selected, dense, false, { click(f) }) { long(f) } } } }
        }
    }
}
@Composable private fun Crumbs(vm: MainVM, t: Tab, on: Boolean, go: (File) -> Unit) {
    val (rn, r) = vm.roots.filter { Roots.inside(t.dir, it.second) }.maxByOrNull { it.second.path.length } ?: return
    val parts = generateSequence(t.dir) { if (it == r) null else it.parentFile }.toList().reversed(); val st = rememberScrollState()
    LaunchedEffect(t.dir, st.maxValue) { st.scrollTo(st.maxValue) }
    Row(Modifier.fillMaxWidth().background(if (on && vm.dual) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).horizontalScroll(st).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, d -> if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (d == r) rn else d.name, Modifier.clickable { go(d) }.padding(8.dp, 9.dp), fontSize = 13.sp, maxLines = 1, color = if (i == parts.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary) }
    }
}
