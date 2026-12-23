package com.dm.filemanager.ui

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dm.filemanager.*
import com.dm.filemanager.core.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

val LocalDark = staticCompositionLocalOf { false }
/** 主色渐变，用在首页大卡片、图标底等地方 */
val LocalGrad = staticCompositionLocalOf { listOf(Color(0xFF3B82F6), Color(0xFF6366F1)) }
private fun style(pri: Long, onPri: Long, sel: Long, onSel: Long, bg: Long, card: Long, high: Long, line: Long, text: Long, mute: Long, d: Boolean) = (if (d) darkColorScheme() else lightColorScheme()).copy(
    primary = Color(pri), onPrimary = Color(onPri), primaryContainer = Color(sel), onPrimaryContainer = Color(onSel), secondaryContainer = Color(sel), onSecondaryContainer = Color(onSel), background = Color(bg), onBackground = Color(text), surface = Color(bg), onSurface = Color(text),
    surfaceVariant = Color(high), onSurfaceVariant = Color(mute), outline = Color(mute), outlineVariant = Color(line), surfaceContainer = Color(card), surfaceContainerLow = Color(card), surfaceContainerHigh = Color(card), surfaceContainerHighest = Color(high), error = Color(if (d) 0xFFFF8A80 else 0xFFC62828))
/** 和 DM 一样的三种风格 */
private val White = style(0xFF1A6EF5, 0xFFFFFFFF, 0xFFE3EDFF, 0xFF12306B, 0xFFF2F4F8, 0xFFFFFFFF, 0xFFE7EBF2, 0xFFE8EBF0, 0xFF1D2129, 0xFF666D78, false)
private val Black = style(0xFF6DA2FF, 0xFF071A3B, 0xFF2A3A55, 0xFFDCE8FF, 0xFF121418, 0xFF1F2227, 0xFF2D3138, 0xFF2E3238, 0xFFE6E8EB, 0xFF9AA0AA, true)
private val Green = style(0xFF15803D, 0xFFFFFFFF, 0xFFDCEFDC, 0xFF14401F, 0xFFEAF4E7, 0xFFF8FCF6, 0xFFDCEBD8, 0xFFDCEAD8, 0xFF2B3A2E, 0xFF5C6E5F, false)

val STYLES = listOf("auto" to "跟随手机", "default" to "白色", "dark" to "黑色", "green" to "护眼绿")
@Composable fun DMTheme(style: String, content: @Composable () -> Unit) {
    val dark = style == "dark" || (style == "auto" && isSystemInDarkTheme()); val green = style == "green"
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(dark) { (view.context as? android.app.Activity)?.window?.let { w -> androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
    CompositionLocalProvider(LocalDark provides dark, LocalGrad provides if (green) listOf(Color(0xFF2FA85A), Color(0xFF15703A)) else listOf(Color(0xFF3B82F6), Color(0xFF5B55E8))) {
        MaterialTheme(if (dark) Black else if (green) Green else White, shapes = Shapes(extraLarge = RoundedCornerShape(26.dp), extraSmall = RoundedCornerShape(16.dp)), content = content) }
}
private fun icon(d: String) = ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()
val IcFolder = icon("M10,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8l-2,-2z")
/** 两层颜色的文件夹 */
val FolderArt = ImageVector.Builder("f", 48.dp, 48.dp, 24f, 24f).addPath(addPathNodes("M4.2,4h5.1c0.6,0 1.1,0.25 1.5,0.65L12.2,6h7.6C21,6 22,7 22,8.2v9.6c0,1.2 -1,2.2 -2.2,2.2H4.2C3,20 2,19 2,17.8V6.2C2,5 3,4 4.2,4z"), fill = SolidColor(Color(0xFFE39A1F)))
    .addPath(addPathNodes("M4.2,8.6h15.6C21,8.6 22,9.6 22,10.8v7c0,1.2 -1,2.2 -2.2,2.2H4.2C3,20 2,19 2,17.8v-7C2,9.6 3,8.6 4.2,8.6z"), fill = SolidColor(Color(0xFFFFC857))).build()
val IcMove = icon("M20,6h-8l-2,-2H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2zM12,17v-3H8v-3h4V8l4.5,4.5L12,17z")
val IcLock = icon("M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z")
val IcLink = icon("M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7c-1.71,0 -3.1,-1.39 -3.1,-3.1zM8,13h8v-2H8v2zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5z")
val IcPower = icon("M13,3h-2v10h2V3zM17.83,5.17l-1.42,1.42C17.99,7.86 19,9.81 19,12c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7c0,-2.19 1.01,-4.14 2.58,-5.42L6.17,5.17C4.23,6.82 3,9.26 3,12c0,4.97 4.03,9 9,9s9,-4.03 9,-9c0,-2.74 -1.23,-5.18 -3.17,-6.83z")
val IcSend = icon("M2.01,21L23,12 2.01,3 2,10l15,2 -15,2z")
val IcGrid = icon("M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z")
val IcRows = icon("M3,5h18v2H3zM3,11h18v2H3zM3,17h18v2H3z")
val IcSort = icon("M3,18h6v-2H3v2zM3,6v2h18V6H3zM3,13h12v-2H3v2z")
val IcPc = icon("M20,18c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2H4C2.9,4 2,4.9 2,6v10c0,1.1 0.9,2 2,2H0v2h24v-2h-4zM4,6h16v10H4V6z")

val IcCloud = icon("M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM14,13v4h-4v-4H7l5,-5 5,5h-3z")
val IcCamera = icon("M12,9.2a3.2,3.2 0,1 0,0.001 0zM9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9zM12,17.5c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z")
val IcMic = icon("M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z")
val IcShare = icon("M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92s2.92,-1.31 2.92,-2.92 -1.31,-2.92 -2.92,-2.92z")
val IcInfo = icon("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM13,17h-2v-6h2v6zM13,9h-2V7h2v2z")
val IcOut = icon("M19,19H5V5h7V3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2v7zM14,3v2h3.59l-9.83,9.83 1.41,1.41L19,6.41V10h2V3h-7z")
val IcSwap = icon("M6.99,11L3,15l3.99,4v-3H14v-2H6.99v-3zM21,9l-3.99,-4v3H10v2h7.01v3L21,9z")
val IcDown = icon("M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z")
val IcImage = icon("M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z")
val IcVideo = icon("M8,5v14l11,-7z")
val IcAudio = icon("M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z")
val IcDoc = icon("M14,2H6c-1.1,0 -2,0.9 -2,2v16c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V8l-6,-6zM16,18H8v-2h8v2zM16,14H8v-2h8v2zM13,9V3.5L18.5,9H13z")
val IcZip = icon("M20.54,5.23l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6c-0.47,0 -0.88,0.21 -1.16,0.55L3.46,5.23C3.17,5.57 3,6.02 3,6.5V19c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5c0,-0.48 -0.17,-0.93 -0.46,-1.27zM12,17.5L6.5,12H10v-2h4v2h3.5L12,17.5zM5.12,5l0.81,-1h12l0.94,1H5.12z")
val IcPhone = icon("M17,1H7c-1.1,0 -2,0.9 -2,2v18c0,1.1 0.9,2 2,2h10c1.1,0 2,-0.9 2,-2V3c0,-1.1 -0.9,-2 -2,-2zM17,19H7V5h10v14z")
val IcPie = icon("M11,2v20c-5.07,-0.5 -9,-4.79 -9,-10s3.93,-9.5 9,-10zM13.03,2v8.99H22c-0.47,-4.74 -4.24,-8.52 -8.97,-8.99zM13.03,13.01V22c4.74,-0.47 8.5,-4.25 8.97,-8.99h-8.97z")
val IcSweep = icon("M15,16h4v2h-4zM15,8h7v2h-7zM15,12h6v2h-6zM3,18c0,1.1 0.9,2 2,2h6c1.1,0 2,-0.9 2,-2V8H3v10zM14,5h-3l-1,-1H6L5,5H2v2h12z")
val IcApps = icon("M4,8h4V4H4v4zM10,20h4v-4h-4v4zM4,20h4v-4H4v4zM4,14h4v-4H4v4zM10,14h4v-4h-4v4zM16,4v4h4V4h-4zM10,8h4V4h-4v4zM16,14h4v-4h-4v4zM16,20h4v-4h-4v4z")
val IcGone = icon("M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8.46,11.88l1.41,-1.41L12,12.59l2.12,-2.12 1.41,1.41L13.41,14l2.12,2.12 -1.41,1.41L12,15.41l-2.12,2.12 -1.41,-1.41L10.59,14l-2.13,-2.12zM15.5,4l-1,-1h-5l-1,1H5v2h14V4z")
val IcCopy = icon("M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z")

val timeFmt get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
/** 用“内部存储/下载”这样的说法代替很长的系统路径 */
fun pretty(d: File): String { val r = Roots.of(d) ?: return d.path; return (if (r == Roots.list.first()) "内部存储" else r.name) + d.path.removePrefix(r.path) }
fun Kind.color() = when (this) {
    Kind.IMAGE -> Color(0xFFE0457B); Kind.VIDEO -> Color(0xFF9A4BD6); Kind.AUDIO -> Color(0xFF5B6BE0); Kind.DOC -> Color(0xFFD08A1D)
    Kind.ARCHIVE -> Color(0xFF2E86C9); Kind.APK -> Color(0xFF5E9E12); Kind.OTHER -> Color(0xFF7A8582)
}
fun Kind.glyph() = when (this) { Kind.IMAGE -> IcImage; Kind.VIDEO -> IcVideo; Kind.AUDIO -> IcAudio; Kind.ARCHIVE -> IcZip; else -> null }
/** 深色界面里把颜色提亮，保证看得清 */
@Composable fun Color.tone() = if (LocalDark.current) androidx.compose.ui.graphics.lerp(this, Color.White, 0.3f) else this
/** 渐变色方圆图标 */
@Composable fun Circle(i: ImageVector?, c: Color, s: Dp = 46.dp, text: String = "") = Box(Modifier.size(s).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, 0.22f), c)), RoundedCornerShape(s * 0.32f)), Alignment.Center) {
    if (i != null) Icon(i, null, Modifier.size(s * 0.5f), tint = Color.White) else Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (s.value * 0.27f).sp) }
@Composable fun Panel(m: Modifier = Modifier, c: @Composable ColumnScope.() -> Unit) = Column(m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer), content = c)

/** PDF 第一页、安装包图标、歌曲封面 */
object Thumb {
    /** 图片、视频的小预览图，跟着文件一起加密保存 */
    fun small(f: File): ByteArray? = runCatching { val k = Kind.of(f.name); val n = 400
        val b: android.graphics.Bitmap = when (k) {
            Kind.IMAGE -> { val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeFile(f.path, o); var s = 1; while (minOf(o.outWidth, o.outHeight) / (s * 2) >= n) s *= 2
                val x = android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
                val r = runCatching { when (android.media.ExifInterface(f.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f } }.getOrDefault(0f)
                if (r == 0f) x else android.graphics.Bitmap.createBitmap(x, 0, 0, x.width, x.height, android.graphics.Matrix().apply { postRotate(r) }, true) }
            Kind.VIDEO -> android.media.MediaMetadataRetriever().let { m -> try { m.setDataSource(f.path); m.getFrameAtTime(-1) } finally { m.release() } } ?: return null
            else -> return null }
        val z = n.toFloat() / minOf(b.width, b.height); val t = if (z >= 1f) b else android.graphics.Bitmap.createScaledBitmap(b, (b.width * z).toInt().coerceAtLeast(1), (b.height * z).toInt().coerceAtLeast(1), true)
        java.io.ByteArrayOutputStream().also { t.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray() }.getOrNull()
    private val mem = object : android.util.LruCache<String, android.graphics.Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: android.graphics.Bitmap) = v.byteCount }
    private fun key(f: File) = f.path + f.lastModified()
    fun peek(f: File) = mem[key(f)]
    fun load(c: Context, f: File): android.graphics.Bitmap? = peek(f) ?: runCatching { when {
        f.extension.equals("pdf", true) -> android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { d -> android.graphics.pdf.PdfRenderer(d).use { r -> r.openPage(0).use { p ->
            android.graphics.Bitmap.createBitmap(300, (300L * p.height / p.width).toInt().coerceIn(1, 900), android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(-1); p.render(it, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } } }
        f.extension.equals("apk", true) -> c.packageManager.getPackageArchiveInfo(f.path, 0)?.applicationInfo?.let { a -> a.sourceDir = f.path; a.publicSourceDir = f.path; val d = a.loadIcon(c.packageManager)
            android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 144, 144); d.draw(android.graphics.Canvas(b)) } }
        Kind.of(f.name) == Kind.AUDIO -> android.media.MediaMetadataRetriever().let { m -> try { m.setDataSource(f.path); m.embeddedPicture?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }) } } finally { m.release() } }
        else -> null
    } }.getOrNull()?.also { mem.put(key(f), it) }
}
/** 简单预览图：图片、视频、PDF、安装包、歌曲封面；words=true 时文本文件显示开头几行 */
@Composable fun Preview(f: File, m: Modifier, glyph: Dp, words: Boolean = false) {
    val kind = Kind.of(f.name); val c = LocalContext.current; val e = f.extension.lowercase(); val own = e == "pdf" || e == "apk" || kind == Kind.AUDIO; val col = kind.color()
    Box(m.background(MaterialTheme.colorScheme.surfaceContainer).background(col.copy(alpha = if (LocalDark.current) 0.26f else 0.14f)), Alignment.Center) {
        val g = kind.glyph()
        if (g != null) Icon(g, null, Modifier.size(glyph), tint = col.tone()) else Text(f.extension.uppercase().take(4).ifEmpty { "文件" }, color = col.tone(), fontSize = (glyph.value * 0.56f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (own) { val b by produceState(Thumb.peek(f), f) { if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Thumb.load(c, f) } }
            b?.let { Image(it.asImageBitmap(), null, if (e == "apk") Modifier.fillMaxSize(0.72f) else Modifier.fillMaxSize(), contentScale = if (e == "apk") ContentScale.Fit else ContentScale.Crop, alignment = Alignment.TopCenter) } }
        if (words && isText(f.name)) { val t by produceState("", f) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { f.inputStream().use { i -> val b = ByteArray(600); val n = i.read(b).coerceAtLeast(0); Search.decode(b.copyOf(n)).let { x -> if (x.second == Charsets.UTF_8) x.first else String(b, 0, n, if (Search.isUtf8(b.copyOf((n - 3).coerceAtLeast(0))) || Search.isUtf8(b.copyOf((n - 2).coerceAtLeast(0))) || Search.isUtf8(b.copyOf((n - 1).coerceAtLeast(0)))) Charsets.UTF_8 else x.second) } } }.getOrDefault("") } }
            if (t.isNotBlank()) Text(t, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f).compositeOver(MaterialTheme.colorScheme.surfaceContainer)).padding(8.dp), fontSize = 9.sp, lineHeight = 12.sp, overflow = TextOverflow.Clip) }
        if (kind == Kind.IMAGE || kind == Kind.VIDEO) { var ok by remember(f) { mutableStateOf(false) }
            AsyncImage(ImageRequest.Builder(c).data(ThumbOf(f)).size(400).build(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { ok = true })
            if (ok && kind == Kind.VIDEO) Icon(IcVideo, null, Modifier.size(glyph).background(Color(0x99000000), androidx.compose.foundation.shape.CircleShape).padding(glyph * 0.12f), tint = Color.White) }
    }
}

@Composable fun FileIcon(f: File, dir: Boolean, s: Dp) =
    if (dir) Box(Modifier.size(s), Alignment.Center) { Image(FolderArt, null, Modifier.size(s)); remember(f) { hint(f)?.glyph }?.let { Icon(it, null, Modifier.offset(y = s * 0.09f).size(s * 0.32f), tint = Color(0xFFB87400)) } }
    else Preview(f, Modifier.size(s).clip(RoundedCornerShape(s * 0.24f)), s * 0.46f)

/** check 不为空时，右边一直显示勾选框，点勾选框选中，点其他地方照常打开 */
@Composable fun FileRow(f: File, selected: Boolean, dense: Boolean, showPath: Boolean, onClick: () -> Unit, check: (() -> Unit)? = null, bytes: Long? = null, edge: Int = -1, mark: Boolean = false, tag: String? = null, onLong: () -> Unit) {
    val dir = remember(f) { f.isDirectory }
    val kids by produceState(-1, f, f.lastModified()) { if (dir && !dense && bytes == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { f.list()?.size ?: -1 } }
    val info = remember(f, f.lastModified(), bytes, kids) { (if (dir) hint(f)?.let { it.name + "  ·  " } ?: "" else "") + (if (dir && bytes == null) (if (kids >= 0) "$kids 项  ·  " else "") else size(bytes ?: f.length()) + "  ·  ") + (if (showPath) pretty(f.parentFile!!) else timeFmt.format(Date(f.lastModified()))) }
    // edge：在卡片里的位置，1 第一行，2 最后一行，3 只有一行，0 中间，-1 不用卡片
    val edges = if (edge >= 0) Modifier.cardRow(edge and 1 == 1, edge and 2 == 2, selected || mark, if (dense) 50.dp else 78.dp, if (dense) 16.dp else 22.dp) else Modifier.fillMaxWidth().background(if (selected || mark) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
    Row(edges
        .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = if (dense) 8.dp else 16.dp, vertical = if (dense) 7.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        FileIcon(f, dir, if (dense) 34.dp else 48.dp)
        Spacer(Modifier.width(if (dense) 8.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = if (dense) 13.sp else 15.5.sp, lineHeight = if (dense) 16.sp else 20.sp)
            if (!dense) Text(info, Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tag != null) Text(tag, Modifier.padding(start = 8.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(7.dp)).padding(6.dp, 1.dp), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (check != null) Checkbox(selected, { check() }) else if (selected) Icon(IcCheck, "已选中", Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) else if (mark && dir) Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
    }
}
/** 图片、视频、最近文件用的方格墙，按日期分组 */
@Composable fun PhotoWall(files: List<File>, sel: List<File>, onClick: (File) -> Unit, onLong: (File) -> Unit) {
    val now0 = files.toList() // 传进来的是会变的列表，拿快照比较，删了才会跟着变
    val days = remember(now0) { val d = SimpleDateFormat("yyyy年M月d日", Locale.CHINA); val now = d.format(Date()); val y = d.format(Date(System.currentTimeMillis() - 86400_000L)); files.groupBy { d.format(Date(it.lastModified())) }.map { (k, v) -> (if (k == now) "今天" else if (k == y) "昨天" else k) to v } }
    val gs = androidx.compose.foundation.lazy.grid.rememberLazyGridState(); KeepVisible(gs, sel.isNotEmpty(), sel.lastOrNull()?.path)
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), gs, contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        days.forEach { (d, l) ->
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { Text(d, Modifier.padding(6.dp, 14.dp, 6.dp, 4.dp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            items(l.size, key = { l[it].path }) { i -> val f = l[i]; Tile(f, f in sel, Modifier.aspectRatio(1f), { onClick(f) }) { onLong(f) } }
        }
    }
}
@Composable fun Tile(f: File, on: Boolean, m: Modifier, click: () -> Unit, long: () -> Unit) = Box(m.clip(RoundedCornerShape(14.dp)).semantics { contentDescription = f.name }.combinedClickable(onClick = click, onLongClick = long)) {
    Preview(f, Modifier.fillMaxSize(), 34.dp, true)
    if (Kind.of(f.name) != Kind.IMAGE && Kind.of(f.name) != Kind.VIDEO) Text(f.name, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)).padding(8.dp, 5.dp), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    else if (Kind.of(f.name) == Kind.VIDEO) Text(f.name, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))).padding(8.dp, 14.dp, 8.dp, 6.dp), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (on) Box(Modifier.matchParentSize().background(Color(0x66000000)), Alignment.TopEnd) { Icon(IcCheck, "已选中", Modifier.padding(6.dp).size(24.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape).padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary) }
}
/** 清理类页面共用的删除确认 */
@Composable fun Erase(vm: MainVM, files: List<File>, bytes: Long, emptyOnly: Set<File> = emptySet(), close: () -> Unit, done: () -> Unit = {}) = AlertDialog(onDismissRequest = close, title = { Text("删除 ${files.size} 项（${size(bytes)}）？") },
    text = { Column { Text("放进回收站：可以还原，清空回收站后才腾出空间。\n彻底删除：马上腾出空间，但找不回来。", lineHeight = 23.sp); Spacer(Modifier.height(16.dp))
        Button({ close(); vm.erase(files, false, emptyOnly, done) }, Modifier.fillMaxWidth()) { Text("放进回收站") }
        OutlinedButton({ close(); vm.erase(files, true, emptyOnly, done) }, Modifier.fillMaxWidth()) { Text("彻底删除", color = MaterialTheme.colorScheme.error) } } }, confirmButton = { TextButton(close) { Text("取消") } })
@Composable fun DeleteBar(n: Int, bytes: Long, off: String? = null, f: () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(off ?: "已选 $n 项，${size(bytes)}", Modifier.weight(1f)); Button(f, enabled = off == null, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = if (LocalDark.current) Color.Black else Color.White)) { Text("删除") } } }

val IcCheck = icon("M9,16.2L4.8,12l-1.4,1.4L9,19 21,7l-1.4,-1.4L9,16.2z")

@Composable fun Page(title: String, vm: MainVM, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, body: @Composable () -> Unit) =
    Scaffold(containerColor = Color.Transparent, topBar = { TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent), title = { Text(title, Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 21.sp, fontWeight = FontWeight.Bold) },
        navigationIcon = { RoundBtn(Icons.AutoMirrored.Filled.ArrowBack, "返回", Modifier.padding(start = 8.dp, end = 4.dp)) { vm.back() } }, actions = actions) }, bottomBar = bottom) { p -> Box(Modifier.padding(p).fillMaxSize()) { body() } }

@Composable fun Empty(t: String, i: ImageVector = IcFolder) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Box(Modifier.size(92.dp).background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { Icon(i, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary) }
    Text(t, Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.5.sp, lineHeight = 22.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
@Composable fun Ask(title: String, text: String, ok: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onDismissRequest = onNo, title = { Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = { Text(text, fontSize = 14.5.sp, lineHeight = 22.sp) },
    confirmButton = { Button({ onNo(); onYes() }, colors = if (danger) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = if (LocalDark.current) Color.Black else Color.White) else ButtonDefaults.buttonColors()) { Text(ok) } }, dismissButton = { TextButton(onNo) { Text("取消") } })
@Composable fun Input(title: String, init: String = "", label: String = "名称", ok: String = "确定", password: Boolean = false, allowEmpty: Boolean = false, check: (String) -> String? = { null }, onNo: () -> Unit, onCancel: () -> Unit = onNo, onYes: (String) -> Unit) {
    var v by remember { mutableStateOf(init) }
    val err = if (v.isEmpty()) null else check(v)
    AlertDialog(onDismissRequest = onCancel, title = { Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold) }, text = {
        OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true, label = { Text(label) }, isError = err != null, supportingText = err?.let { { Text(it) } },
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text))
    }, confirmButton = { Button({ onNo(); onYes(v) }, enabled = err == null && (allowEmpty || v.isNotBlank())) { Text(ok) } }, dismissButton = { TextButton(onCancel) { Text("取消") } })
}

fun uriOf(c: Context, f: File) = FileProvider.getUriForFile(c, "com.dm.filemanager.files", f)
fun mimeOf(f: File) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
fun share(c: Context, files: List<File>, vm: MainVM) {
    if (files.any(vm::inVault)) { vm.message = "私密文件要先取出，才能分享"; return }
    val l = files.filter { it.isFile }
    if (l.isEmpty()) { vm.message = "文件夹不能直接分享，请先压缩"; return }
    val i = if (l.size == 1) Intent(Intent.ACTION_SEND).setType(mimeOf(l[0])).putExtra(Intent.EXTRA_STREAM, uriOf(c, l[0]))
    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(l.map { uriOf(c, it) }))
    i.clipData = android.content.ClipData.newRawUri(null, uriOf(c, l[0])).apply { l.drop(1).forEach { addItem(android.content.ClipData.Item(uriOf(c, it))) } }
    c.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "分享"))
    if (l.size < files.size) vm.message = "已跳过文件夹，请先压缩再分享"
}
fun openOther(c: Context, f: File, vm: MainVM) = if (vm.inVault(f)) vm.message = "私密文件要先取出，才能用其他应用打开" else try {
    c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(c, f), mimeOf(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
} catch (e: Exception) { vm.message = "手机上没有能打开它的应用" }

fun openFile(c: Context, f: File, vm: MainVM, siblings: List<File> = listOf(f)) {
    val e = f.extension.lowercase()
    when {
        e == "pdf" -> vm.push(Screen.Pdf(f))
        Kind.of(f.name) == Kind.IMAGE -> { val l = siblings.filter { Kind.of(it.name) == Kind.IMAGE }.ifEmpty { listOf(f) }; vm.push(Screen.Images(l, l.indexOf(f).coerceAtLeast(0))) }
        Kind.of(f.name).let { it == Kind.VIDEO || it == Kind.AUDIO } -> vm.push(Screen.Media(f))
        Kind.of(f.name) == Kind.ARCHIVE -> vm.push(Screen.Zip(f))
        isText(f.name) -> vm.push(Screen.Text(f))
        else -> openOther(c, f, vm)
    }
}

/** 选中文件后的底部操作栏 */
@Composable fun Actions(vm: MainVM, files: List<File>, here: File?, otherPane: File?, clear: () -> Unit) {
    val c = LocalContext.current; var dlg by remember { mutableStateOf("") }; val close = { dlg = "" }
    var more by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), shadowElevation = 10.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(6.dp, 6.dp)) {
            @Composable fun B(t: String, i: ImageVector, m: Modifier, red: Boolean = false, f: () -> Unit) = Column(m.clip(RoundedCornerShape(14.dp)).clickable(onClick = f).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { val col = if (red) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface; Icon(i, null, Modifier.size(23.dp), tint = col); Text(t, Modifier.padding(top = 4.dp), fontSize = 12.sp, color = col) }
            B("复制", IcCopy, Modifier.weight(1f)) { vm.clip = Clip(files.toList(), false); clear(); vm.message = "已复制，到目标文件夹点“粘贴”" }
            B("移动", IcMove, Modifier.weight(1f)) { vm.clip = Clip(files.toList(), true); clear(); vm.message = "到目标文件夹点“粘贴”" }
            B("删除", IcSweep, Modifier.weight(1f), true) { dlg = "del" }
            B("快传", IcSwap, Modifier.weight(1f)) { val l = files.filter { it.isFile }; if (l.isEmpty()) vm.message = "文件夹请先压缩，再用快传发" else { vm.quickFiles = l; if (l.size < files.size) vm.message = "已跳过文件夹，请先压缩再发"; clear(); vm.push(Screen.Quick) } }
            Box(Modifier.weight(1f)) { B("更多操作", androidx.compose.material.icons.Icons.Default.MoreVert, Modifier.fillMaxWidth()) { more = true }
                DropdownMenu(more, { more = false }) { @Composable fun M(t: String, f: () -> Unit) = DropdownMenuItem({ Text(t) }, { more = false; f() })
                    M(if (files.size == 1) "重命名" else "批量改名") { dlg = if (files.size == 1) "ren" else "batch" }; M("分享") { share(c, files, vm) }; M("放进私密文件夹") { val l = files.toList(); clear(); vm.toVault(l) }; M("压缩成 ZIP") { dlg = "zip" }
                    if (files.all { it.isFile && Kind.of(it.name) == Kind.IMAGE }) M("合成 PDF") { val l = files.toList(); vm.makePdf(l, clear) }
                    if (files.all { it.isFile && Kind.of(it.name).let { k -> k == Kind.IMAGE || k == Kind.VIDEO } }) M(if (files.all { Kind.of(it.name) == Kind.IMAGE }) "把图片压小" else "把视频压小") { dlg = "small" }
                    if (otherPane != null) M("复制到另一栏") { dlg = "other" }
                    if (files.size == 1) { if (files[0].isFile) M("用其他应用打开") { openOther(c, files[0], vm) } else M(if (files[0] in vm.marks) "取消收藏" else "收藏") { vm.toggleMark(files[0]); clear() }; M("详情") { dlg = "info" } } } }
        }
    }
    val fs = remember(dlg) { files.toList() }
    when (dlg) {
        "del" -> Ask("删除 ${fs.size} 项？", "会放进回收站，可以随时还原。", "删除", true, close) { vm.trash(fs, clear) }
        "ren" -> Input("重命名", fs[0].name, check = FileOps::nameError, onNo = close) { n -> vm.run("重命名", done = { _: File -> clear() }) { FileOps.rename(fs[0], n.trim()) } }
        "batch" -> Batch(vm, fs, close, clear)
        "small" -> Smaller(vm, fs, close, clear)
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

/** 底部操作栏出现时列表会变矮：刚选中的那一行如果被挡住，就往上滚到看得见 */
@Composable fun KeepVisible(st: androidx.compose.foundation.lazy.LazyListState, on: Boolean, key: Any?) = LaunchedEffect(on) { if (on && key != null) { repeat(3) { withFrameNanos { } }
    val l = st.layoutInfo; val x = l.visibleItemsInfo.firstOrNull { it.key == key }; val end = l.viewportEndOffset - l.afterContentPadding
    if (x == null) { val i = l.visibleItemsInfo.lastOrNull()?.size ?: 0; st.animateScrollBy(i * 2f) } else if (x.offset + x.size > end) st.animateScrollBy((x.offset + x.size - end).toFloat() + 12f) } }
@Composable fun KeepVisible(st: androidx.compose.foundation.lazy.grid.LazyGridState, on: Boolean, key: Any?) = LaunchedEffect(on) { if (on && key != null) { repeat(3) { withFrameNanos { } }
    val l = st.layoutInfo; val x = l.visibleItemsInfo.firstOrNull { it.key == key }; val end = l.viewportEndOffset - l.afterContentPadding
    if (x == null) { val i = l.visibleItemsInfo.lastOrNull()?.size?.height ?: 0; st.animateScrollBy(i.toFloat()) } else if (x.offset.y + x.size.height > end) st.animateScrollBy((x.offset.y + x.size.height - end).toFloat() + 12f) } }
