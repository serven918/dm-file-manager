package com.dm.filemanager.core

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 用手机自带的编码器压缩视频；在后台线程调用 */
@OptIn(UnstableApi::class) object VideoShrink {
    fun run(c: Context, f: File, l: Kit.Level, p: Progress): File? {
        val m = MediaMetadataRetriever(); val (w, h, rate) = try { m.setDataSource(f.path); 
            fun g(k: Int) = m.extractMetadata(k)?.toIntOrNull() ?: 0
            val a = g(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val b = g(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT); val t = g(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0; if (a <= 0 || b <= 0) throw IOException("打不开这个视频：${f.name}")
            Triple(if (t) b else a, if (t) a else b, g(MediaMetadataRetriever.METADATA_KEY_BITRATE)) } catch (e: RuntimeException) { throw IOException("打不开这个视频：${f.name}") } finally { m.release() }
        val bits = l.rate; if (rate in 1..(bits * 11 / 10)) return null // 本来就很小了
        val dir = f.parentFile!!; val need = f.length(); if (dir.usableSpace < need) throw IOException("空间不够，还需要 ${size(need)}")
        val tmp = FileOps.unique(dir, ".dm-tmp-${System.nanoTime()}.mp4"); val gate = CountDownLatch(1); var err: Throwable? = null; var part = 0; var tr: Transformer? = null; val ui = Handler(Looper.getMainLooper())
        ui.post { try { val (nw, nh) = Kit.box(w, h, l.video)
            tr = Transformer.Builder(c).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(DefaultEncoderFactory.Builder(c).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bits).build()).build())
                .addListener(object : Transformer.Listener { override fun onCompleted(x: Composition, r: ExportResult) { gate.countDown() }
                    override fun onError(x: Composition, r: ExportResult, e: ExportException) { err = e; gate.countDown() } }).build()
            tr!!.start(EditedMediaItem.Builder(MediaItem.fromUri(android.net.Uri.fromFile(f))).setEffects(Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(nw, nh, Presentation.LAYOUT_SCALE_TO_FIT)))).build(), tmp.path) } catch (e: Throwable) { err = e; gate.countDown() } }
        try { val hold = ProgressHolder()
            while (!gate.await(400, TimeUnit.MILLISECONDS)) { ui.post { tr?.let { if (gate.count > 0 && it.getProgress(hold) == Transformer.PROGRESS_STATE_AVAILABLE) part = hold.progress } }; p.say("${f.name}\n$part%") }
            err?.let { Log.add("压缩视频", it); throw IOException("这个视频压缩不了：${f.name}") }
            if (tmp.length() == 0L) throw IOException("压缩失败：${f.name}"); if (tmp.length() >= f.length() * 0.9) { tmp.delete(); return null }
            val t = FileOps.unique(dir, f.nameWithoutExtension + "_压缩.mp4"); if (!tmp.renameTo(t)) throw IOException("保存失败：${f.name}"); t.setLastModified(f.lastModified()); return t
        } catch (e: Throwable) { val done = CountDownLatch(1); ui.post { runCatching { tr?.cancel() }; done.countDown() }; done.await(3, TimeUnit.SECONDS); tmp.delete(); throw e } }
}
