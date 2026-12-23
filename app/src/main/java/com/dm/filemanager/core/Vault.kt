package com.dm.filemanager.core

import org.json.JSONObject
import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 私密文件夹。文件用 AES-256-GCM 加密后放在内部存储的隐藏文件夹里，卸载重装后输入原来的密码还能打开。
 * 密码只用来锁住随机生成的主钥匙，所以改密码不用重新加密文件。密码和主钥匙都不会明文存在手机上。
 */
object Vault {
    const val DIR = ".DMPrivate"
    private const val CHUNK = 256 * 1024
    private const val TAG = 16
    private val MAGIC = "DMV1".toByteArray()
    private val rnd = SecureRandom()
    class Item(val file: File, val name: String, val origin: File, val time: Long, val size: Long, val added: Long, val thumb: ByteArray?)
    class WrongPassword : IOException("密码不对")

    fun dir() = File(Roots.list.firstOrNull() ?: throw IOException("找不到内部存储"), DIR)
    fun exists() = Roots.list.isNotEmpty() && (File(dir(), "key.json").isFile || File(dir(), "key.bak").isFile)
    fun bytes(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun gcm(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray? = null) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); if (aad != null) updateAAD(aad) }
    private fun stretch(pw: String, salt: ByteArray, n: Int): ByteArray = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw.toCharArray(), salt, n, 256)).encoded

    fun pwError(s: String) = if (s.length < 6) "至少 6 位" else null
    private fun sync(f: File, b: ByteArray) { val t = File(f.path + ".new"); FileOutputStream(t).use { it.write(b); it.fd.sync() }; if (!t.renameTo(f)) throw IOException("保存失败，请检查存储空间") }
    /** 设置或更换密码：主钥匙不变，两份备份逐个更新 */
    fun setPassword(master: ByteArray, pw: String) {
        pwError(pw)?.let { throw IOException(it) }
        val salt = bytes(16); val iv = bytes(12); val n = 210_000
        val j = JSONObject().put("v", 1).put("n", n).put("salt", hex(salt)).put("iv", hex(iv)).put("key", hex(gcm(Cipher.ENCRYPT_MODE, stretch(pw, salt, n), iv).doFinal(master))).toString().toByteArray()
        val d = dir(); if (!d.isDirectory && !d.mkdirs()) throw IOException("无法创建私密文件夹")
        File(d, ".nomedia").createNewFile(); sync(File(d, "key.json"), j)
        if (!unlock(pw).contentEquals(master)) throw IOException("设置失败，请重试"); sync(File(d, "key.bak"), j)
    }
    fun create(pw: String): ByteArray { if (exists()) throw IOException("已经有私密文件夹了"); return bytes(32).also { setPassword(it, pw) } }
    fun unlock(pw: String): ByteArray {
        var seen = false
        for (n in listOf("key.json", "key.bak")) {
            val j = runCatching { JSONObject(File(dir(), n).readText()).also { it.getInt("n"); it.getString("key") } }.getOrNull() ?: continue; seen = true
            try { return gcm(Cipher.DECRYPT_MODE, stretch(pw, unhex(j.getString("salt")), j.getInt("n")), unhex(j.getString("iv"))).doFinal(unhex(j.getString("key"))) } catch (e: AEADBadTagException) { }
        }
        throw if (seen) WrongPassword() else IOException("私密文件夹的钥匙文件坏了或被删掉了")
    }
    /** 忘记密码时重新开始：旧文件改名留着，不删除 */
    fun startOver(): File { val to = FileOps.unique(dir().parentFile!!, "DM旧私密文件"); if (!dir().renameTo(to)) throw IOException("操作失败"); return to }

    // 每个文件用自己的钥匙；第 0 段是文件信息，第 1 段是预览图，后面是内容
    private fun fileKey(master: ByteArray, salt: ByteArray) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(master, "HmacSHA256")) }.doFinal(salt)
    private fun iv(i: Long): ByteArray = ByteBuffer.allocate(12).putInt(0).putLong(i).array()
    private fun DataOutputStream.part(k: ByteArray, i: Long, b: ByteArray, n: Int = b.size) { val e = gcm(Cipher.ENCRYPT_MODE, k, iv(i)).doFinal(b, 0, n); writeInt(e.size); write(e) }
    private fun DataInputStream.part(k: ByteArray, i: Long): ByteArray { val n = readInt(); if (n < TAG || n > CHUNK + 64 * 1024) throw IOException("私密文件已损坏"); val b = ByteArray(n); readFully(b)
        return try { gcm(Cipher.DECRYPT_MODE, k, iv(i)).doFinal(b) } catch (e: AEADBadTagException) { throw IOException("私密文件已损坏") } }
    private class Head(val key: ByteArray, val meta: JSONObject, val thumb: ByteArray)
    private fun head(i: DataInputStream, master: ByteArray): Head { val m = ByteArray(4); i.readFully(m); if (!m.contentEquals(MAGIC)) throw IOException("不是私密文件"); val s = ByteArray(32); i.readFully(s)
        val k = fileKey(master, s); return Head(k, JSONObject(String(i.part(k, 0))), i.part(k, 1)) }
    private fun open(f: File) = DataInputStream(BufferedInputStream(FileInputStream(f), CHUNK))

    fun list(master: ByteArray): Pair<List<Item>, Int> { var bad = 0
        val l = dir().listFiles { f -> f.name.endsWith(".dmv") }.orEmpty().mapNotNull { f -> runCatching { open(f).use { i -> val h = head(i, master); val m = h.meta
            Item(f, m.getString("name"), File(m.getString("path")), m.getLong("time"), m.getLong("size"), m.getLong("added"), h.thumb.takeIf { it.isNotEmpty() }) } }.getOrElse { bad++; null } }
        return l.sortedByDescending { it.added } to bad }
    fun cleanParts() { dir().listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() } }

    private fun decode(f: File, master: ByteArray, p: Progress, out: (ByteArray) -> Unit): JSONObject = open(f).use { i -> val h = head(i, master); val size = h.meta.getLong("size"); var got = 0L; var n = 2L
        while (got < size) { p.check(); val b = i.part(h.key, n++); if (b.isEmpty()) throw IOException("私密文件已损坏"); got += b.size; out(b); p.add(b.size, h.meta.getString("name")) }
        if (got != size) throw IOException("私密文件已损坏"); h.meta }

    /** 放进来：先写好加密文件，再整个读一遍核对内容，确认没问题才删除原文件 */
    fun put(f: File, master: ByteArray, thumb: ByteArray?, p: Progress): File {
        val d = dir(); if (Roots.inside(f, d)) throw IOException("文件已经在私密文件夹里")
        val len = f.length(); val time = f.lastModified()
        if (d.usableSpace < len + len / 1000 + (1 shl 20)) throw IOException("空间不够：放进来时要先多存一份，还需要 ${size(len)}")
        val id = UUID.randomUUID().toString(); val part = File(d, "$id.part"); val salt = bytes(32); val k = fileKey(master, salt); val sum = java.security.MessageDigest.getInstance("SHA-256")
        try {
            FileOutputStream(part).use { fo -> val o = DataOutputStream(BufferedOutputStream(fo, CHUNK)); o.write(MAGIC); o.write(salt)
                o.part(k, 0, JSONObject().put("name", f.name).put("path", f.path).put("time", time).put("size", len).put("added", System.currentTimeMillis()).toString().toByteArray()); o.part(k, 1, thumb?.takeIf { it.size < CHUNK } ?: ByteArray(0))
                DataInputStream(FileInputStream(f)).use { i -> val b = ByteArray(CHUNK); var left = len; var n = 2L
                    while (left > 0) { p.check(); val m = minOf(left, CHUNK.toLong()).toInt(); i.readFully(b, 0, m); sum.update(b, 0, m); o.part(k, n++, b, m); left -= m; p.add(m, f.name) }
                    if (i.read() >= 0) throw IOException("文件正在变化，请稍后再试：${f.name}") }
                o.flush(); fo.fd.sync() }
            val back = java.security.MessageDigest.getInstance("SHA-256"); decode(part, master, p) { back.update(it) }
            if (!back.digest().contentEquals(sum.digest())) throw IOException("核对失败，原文件没有动：${f.name}")
            if (f.length() != len || f.lastModified() != time) throw IOException("文件正在变化，请稍后再试：${f.name}")
            val to = File(d, "$id.dmv"); if (!part.renameTo(to)) throw IOException("保存失败，原文件没有动：${f.name}")
            if (!f.delete() && f.exists()) { to.delete(); throw IOException("原文件删不掉，已取消：${f.name}") }
            return to
        } catch (e: Exception) { part.delete(); throw e }
    }
    /** 解到指定文件；中途失败不留半成品 */
    fun export(i: Item, master: ByteArray, to: File, p: Progress) {
        if (to.parentFile!!.usableSpace < i.size + (1 shl 20)) throw IOException("空间不够，还需要 ${size(i.size)}")
        try { FileOutputStream(to).use { o -> decode(i.file, master, p) { b -> o.write(b) }; o.fd.sync() }; to.setLastModified(i.time) } catch (e: Exception) { to.delete(); throw e } }
    /** 取出，放回原来的位置；原来的文件夹没了就重新建 */
    fun take(i: Item, master: ByteArray, p: Progress): File {
        val root = Roots.of(i.origin); var d = i.origin.parentFile!!
        if (root == null || (!d.isDirectory && !d.mkdirs())) { d = File(Roots.list.first(), "Download/私密取出"); if (!d.isDirectory && !d.mkdirs()) throw IOException("无法创建文件夹") }
        val tmp = FileOps.unique(d, ".dm-tmp-${System.nanoTime()}"); export(i, master, tmp, p)
        val t = FileOps.unique(d, i.name); if (!tmp.renameTo(t)) { tmp.delete(); throw IOException("取出失败：${i.name}") }
        t.setLastModified(i.time); i.file.delete(); return t
    }
}
