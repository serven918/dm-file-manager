package com.dm.filemanager.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.dm.filemanager.core.Kind
import com.dm.filemanager.core.Roots
import java.io.File

// 全软件统一的开关、勾选、标签。和系统控件同名，这个包里的页面会自动用这里的。

@Composable fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, label = "x"); val col by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f), label = "c")
    Box(modifier.then(if (onCheckedChange != null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange) else Modifier).size(50.dp, 48.dp), Alignment.CenterStart) {
        Box(Modifier.size(50.dp, 30.dp).background(if (enabled) col else col.copy(alpha = col.alpha * 0.5f), CircleShape)); Box(Modifier.offset(x = x).size(24.dp).shadow(2.dp, CircleShape).background(if (checked && LocalDark.current) Color(0xFF14243F) else Color.White, CircleShape)) } }

@Composable private fun Ring(on: Boolean, half: Boolean) = Box(Modifier.size(24.dp).background(if (on || half) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).then(if (on || half) Modifier else Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)), Alignment.Center) {
    if (on) Icon(IcCheck, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onPrimary) else if (half) Box(Modifier.size(11.dp, 2.5.dp).background(MaterialTheme.colorScheme.onPrimary, CircleShape)) }
@Composable fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) = Box(modifier.clip(CircleShape).then(if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange) else Modifier).size(48.dp), Alignment.Center) { Ring(checked, false) }
@Composable fun TriStateCheckbox(state: ToggleableState, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.clip(CircleShape).triStateToggleable(state, role = Role.Checkbox, onClick = onClick).size(48.dp), Alignment.Center) { Ring(state == ToggleableState.On, state == ToggleableState.Indeterminate) }

/** 圆角标签：选中的是主色，没选的是浅底，没有黑边框 */
@Composable fun FilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val s = MaterialTheme.colorScheme; val bg = if (selected) (if (danger) s.error else s.primary) else s.surfaceContainerHighest; val fg = if (!selected) s.onSurface else if (danger) (if (LocalDark.current) Color.Black else Color.White) else s.onPrimary
    Row(modifier.height(36.dp).clip(CircleShape).background(bg).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides fg) { ProvideTextStyle(TextStyle(fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = fg)) { if (danger && selected) Icon(IcCheck, null, Modifier.padding(end = 5.dp).size(16.dp)); label(); trailing?.invoke() } } } }

/** 顶栏按钮的底色：深色界面里亮一点才看得清 */
@Composable fun raised() = if (LocalDark.current) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer
/** 圆形图标按钮，顶栏用 */
@Composable fun RoundBtn(i: ImageVector, name: String, m: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, f: () -> Unit) = Box(m.size(42.dp).clip(CircleShape).background(raised()).clickable(onClick = f), Alignment.Center) { Icon(i, name, Modifier.size(22.dp), tint = tint) }

/** 连在一起的卡片行：第一行、最后一行有圆角，中间有细线。inset 是细线左边空多少 */
@Composable fun Modifier.cardRow(first: Boolean, last: Boolean, on: Boolean = false, inset: Dp = 74.dp, r: Dp = 22.dp): Modifier { val line = MaterialTheme.colorScheme.outlineVariant
    val t = if (first) r else 0.dp; val b = if (last) r else 0.dp
    return fillMaxWidth().clip(RoundedCornerShape(t, t, b, b)).background(MaterialTheme.colorScheme.surfaceContainer).background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .drawWithContent { drawContent(); if (!last && !on) drawLine(line, Offset(inset.toPx(), size.height), Offset(size.width - 16.dp.toPx(), size.height), 1.dp.toPx()) } }

/** 浅底彩色图标，工具用 */
@Composable fun Soft(i: ImageVector, c: Color, s: Dp = 48.dp) = Box(Modifier.size(s).background(c.copy(alpha = if (LocalDark.current) 0.24f else 0.13f), RoundedCornerShape(s * 0.34f)), Alignment.Center) { Icon(i, null, Modifier.size(s * 0.5f), tint = c.tone()) }

/** 整个软件的底色：最上面带一点主色，往下慢慢变淡 */
@Composable fun backdrop(): Brush { val s = MaterialTheme.colorScheme; val d = LocalDensity.current; return remember(s, d) { Brush.verticalGradient(listOf(s.primary.copy(alpha = 0.13f).compositeOver(s.background), s.background), endY = with(d) { 300.dp.toPx() }) } }

// ---- 常用文件夹：图标里加小标志，再配上中文说明 ----
class Hint(val name: String, val glyph: ImageVector?)
private val TOP = mapOf("dcim" to Hint("相机照片", IcCamera), "download" to Hint("下载", IcDown), "pictures" to Hint("图片", IcImage), "movies" to Hint("视频", IcVideo), "music" to Hint("音乐", IcAudio), "documents" to Hint("文档", IcDoc), "android" to Hint("应用数据", IcApps),
    "recordings" to Hint("录音", IcMic), "audiobooks" to Hint("有声书", IcAudio), "podcasts" to Hint("播客", IcAudio), "ringtones" to Hint("铃声", IcAudio), "alarms" to Hint("闹钟铃声", IcAudio), "notifications" to Hint("通知铃声", IcAudio), "dm备份" to Hint("提取的安装包", IcCopy))
private val ANY = mapOf("camera" to Hint("相机", IcCamera), "screenshots" to Hint("截图", IcPhone), "weixin" to Hint("微信保存的", IcImage), "kakaotalk" to Hint("KakaoTalk 保存的", IcImage), "call" to Hint("通话录音", IcMic))
fun hint(f: File): Hint? { val n = f.name.lowercase(); return (if (f.parentFile in Roots.list) TOP[n] else null) ?: ANY[n] }
