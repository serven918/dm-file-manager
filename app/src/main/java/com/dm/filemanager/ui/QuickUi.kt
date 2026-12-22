package com.dm.filemanager.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.dm.core.QuickTransfer
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import com.dm.filemanager.web.Quick
import kotlinx.coroutines.*
import java.io.File

@Composable fun QuickPage(vm: MainVM) {
    val c = LocalContext.current; val v = LocalView.current; val preset = vm.quickFiles; var target by remember { mutableStateOf<Triple<String, Int, String>?>(null) }; var manual by remember { mutableStateOf(false) }; var addr by remember { mutableStateOf("") }; var drop by remember { mutableStateOf<Pair<String, String>?>(null) }
    DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }
    LaunchedEffect(Unit) { if (MainVM.testRoots == null) while (true) { withContext(Dispatchers.IO) { Quick.scan() }; delay(3000) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> target?.let { t -> Quick.send(t.first, t.second, t.third, l.mapNotNull { Quick.source(c, it) }) } }
    fun to(host: String, port: Int, name: String) { if (preset.isNotEmpty()) Quick.send(host, port, name, preset.map(QuickTransfer::fileSource)) { vm.quickFiles = emptyList() } else { target = Triple(host, port, name); pick.launch(arrayOf("*/*")) } }
    Page("快传", vm) { LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("同一个 Wi-Fi 里的手机和电脑互传，不走流量，不限大小。对方打开任意一个 DM 软件就能找到。", Modifier.padding(horizontal = 10.dp), fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (preset.isNotEmpty()) item { Panel { Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("要发 ${preset.size} 个文件，${size(preset.sumOf { it.length() })}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); TextButton({ vm.quickFiles = emptyList() }) { Text("取消") } }
            LazyRow(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(preset) { f -> Tile(f, false, Modifier.size(72.dp), {}, {}) } } } }
        Quick.prog?.let { p -> item { Panel { Column(Modifier.padding(18.dp)) { Text(p.text, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
            if (p.total > 0) LinearProgressIndicator({ (p.done.toFloat() / p.total).coerceIn(0f, 1f) }, Modifier.padding(vertical = 10.dp).fillMaxWidth().height(10.dp), gapSize = 0.dp, drawStopIndicator = {}) else LinearProgressIndicator(Modifier.padding(vertical = 10.dp).fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) { Text(if (p.total > 0) "${size(p.done)} / ${size(p.total)}" else "", Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.send) { TextButton({ Quick.pause() }) { Text(if (Quick.paused) "继续" else "暂停") }; TextButton({ Quick.stopSend() }) { Text("停止", color = MaterialTheme.colorScheme.error) } } } } } } }
        item { Column { Head(if (preset.isEmpty()) "附近的设备" else "点设备就发过去"); Panel { if (Quick.devices.isEmpty()) Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp); Text("正在找…请在另一台设备上打开 DM，并连同一个 Wi-Fi", Modifier.padding(start = 14.dp), fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Quick.devices.forEach { d -> val nm = d.name.split(" · ", limit = 2); val known = Quick.known(d); val wait = Quick.linking == Quick.key(d); val busy = Quick.prog != null
                // 一台设备只有一个按钮：没配对过先连接，配对过直接发
                val act = { if (preset.isNotEmpty() || known) to(d.host, d.port, d.name) else Quick.connect(d.host, d.port, d.name) }
                Row(Modifier.fillMaxWidth().clickable(enabled = !busy && Quick.linking == null, onClick = act).padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Circle(if (d.kind == "phone") IcPhone else IcPc, if (d.kind == "phone") Color(0xFF12A085) else Color(0xFF2E86C9), 48.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(nm[0], fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(nm.getOrElse(1) { "DM" }, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).background(if (known) Color(0xFF22A55B) else MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)); Text(if (known) "已配对" else "还没配对", Modifier.padding(start = 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    val m = Modifier.height(42.dp).widthIn(min = 96.dp); val p = PaddingValues(14.dp, 0.dp); val on = !busy && Quick.linking == null
                    if (wait) FilledTonalButton({}, m, enabled = false, contentPadding = p) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Text("连接中", Modifier.padding(start = 8.dp)) }
                    else if (known || preset.isNotEmpty()) Button(act, m, enabled = on, contentPadding = p) { Icon(IcSend, null, Modifier.size(17.dp)); Text(if (preset.isNotEmpty()) "发送" else "发文件", Modifier.padding(start = 7.dp)) }
                    else FilledTonalButton(act, m, enabled = on, contentPadding = p) { Icon(IcLink, null, Modifier.size(18.dp)); Text("连接", Modifier.padding(start = 7.dp)) } } } } 
            if (!manual) TextButton({ manual = true }) { Text("找不到？手动填地址") } else Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { val m = Regex("^\\s*(\\d{1,3}(?:\\.\\d{1,3}){3})[:：](\\d{2,5})\\s*$").find(addr)
                OutlinedTextField(addr, { addr = it }, Modifier.weight(1f), label = { Text("例如 192.168.1.5:50123") }, singleLine = true); Button({ m?.let { to(it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[1]) } }, Modifier.padding(start = 8.dp), enabled = m != null) { Text("发文件") } } } }
        item { Column { Head("这台手机"); Panel { Column(Modifier.padding(18.dp, 14.dp)) { Text(Quick.myName, fontWeight = FontWeight.SemiBold); Text(Quick.address?.let { "地址 $it" } ?: "没有连接 Wi-Fi", Modifier.padding(top = 3.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
        item { Column { Head("已配对的设备"); Panel { if (Quick.pairList.isEmpty()) Text("还没有。第一次互传时要配对一次，以后直接收。", Modifier.padding(18.dp), fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Quick.pairList.forEach { p -> Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(p.second, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); TextButton({ drop = p }) { Text("取消配对", color = MaterialTheme.colorScheme.error) } } } } } }
        item { Column { Head("收到的文件"); Panel { Row(Modifier.fillMaxWidth().padding(18.dp, 12.dp, 12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Text("自动分到 Download/DM 里的图片、视频、音频、文档等文件夹", Modifier.weight(1f), fontSize = 13.5.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); FilledTonalButton({ val d = File(vm.roots[0].second, "Download/DM"); val last = Quick.received.firstOrNull { it.isFile }; if (last != null) vm.reveal(last) else if (d.isDirectory) vm.openDir(d.listFiles { x -> x.isDirectory && !x.name.startsWith(".") }?.maxByOrNull { it.lastModified() } ?: d) else vm.message = "还没有收到过文件" }, Modifier.padding(start = 8.dp)) { Text("打开") } }; Quick.received.forEach { f -> FileRow(f, false, false, true, { openFile(c, f, vm) }) {} } } } }
    } }
    drop?.let { p -> Ask("取消配对？", "“${p.second}”以后要发文件过来，需要重新配对。", "取消配对", true, { drop = null }) { Quick.unpair(p.first) } }
}

/** 不管在哪个页面都会弹出的：别人要连接、输入配对码、收到文件 */
@Composable fun QuickCards(vm: MainVM) {
    val c = LocalContext.current
    LaunchedEffect(Quick.changes) { if (Quick.changes > 0) vm.refresh() }
    LaunchedEffect(Quick.message) { Quick.message?.let { vm.message = it; Quick.message = null } }
    Quick.incoming?.let { (code, from) -> AlertDialog({ Quick.incoming = null }, icon = { Circle(IcPc, Color(0xFF2E86C9), 60.dp) }, title = { Text("快传连接") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(code, fontSize = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp); Text("配对码", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("“$from”想和这台手机连接。\n接受：马上连好，以后它发的文件直接收。\n待定：先不管，对方还能输入配对码。\n不认识的设备请点拒绝。", Modifier.padding(top = 14.dp), lineHeight = 22.sp)
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { val p = PaddingValues(4.dp, 0.dp)
            Button({ Quick.accept() }, Modifier.weight(1f), contentPadding = p) { Text("接受") }; FilledTonalButton({ Quick.incoming = null }, Modifier.weight(1f), contentPadding = p) { Text("待定") }; OutlinedButton({ Quick.reject() }, Modifier.weight(1f), contentPadding = p) { Text("拒绝", color = MaterialTheme.colorScheme.error) } } } }, confirmButton = {}) }
    Quick.ask?.let { a -> var t by remember(a, Quick.askError) { mutableStateOf("") }
        AlertDialog({ Quick.ask = null }, title = { Text("输入配对码") }, text = { Column { Text("“${a.name}”上弹出了 4 位配对码。在那边点“接受”会自动连好，也可以在这里输入：", lineHeight = 22.sp)
            OutlinedTextField(t, { x -> t = x.filter { it.isDigit() }.take(4); if (t.length == 4) Quick.confirm(a, t) }, Modifier.padding(top = 12.dp).fillMaxWidth(), singleLine = true, isError = Quick.askError != null, supportingText = Quick.askError?.let { { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), textStyle = TextStyle(fontSize = 28.sp, letterSpacing = 10.sp, textAlign = TextAlign.Center)) } },
            confirmButton = {}, dismissButton = { TextButton({ Quick.ask = null }) { Text("取消") } }) }
    Quick.arrived?.let { (from, l) -> val groups = l.groupBy { it.parentFile }.values.toList(); AlertDialog({ Quick.arrived = null }, title = { Text("收到 ${l.size} 个文件") }, text = { Column { Text("来自：$from", fontSize = 13.sp); LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(l.take(20)) { f -> Tile(f, false, Modifier.size(84.dp), { Quick.arrived = null; openFile(c, f, vm, l) }) {} } }
        // 收到几种类型：每个文件夹一个按钮，点了直接进去
        if (groups.size > 1) { Text("打开文件夹", Modifier.padding(top = 16.dp, bottom = 6.dp), fontSize = 13.sp); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { groups.forEach { g -> FilledTonalButton({ Quick.arrived = null; vm.reveal(g[0]) }, contentPadding = PaddingValues(14.dp, 0.dp)) { Text("${g[0].parentFile?.name}（${g.size}）") } } } } } },
        confirmButton = { Button({ Quick.arrived = null; openFile(c, l[0], vm, l) }) { Text("打开") } }, dismissButton = { if (groups.size == 1) TextButton({ Quick.arrived = null; vm.reveal(l[0]) }) { Text("打开文件夹") } }) }
}
