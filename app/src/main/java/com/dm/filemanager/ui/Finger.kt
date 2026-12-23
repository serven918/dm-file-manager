package com.dm.filemanager.ui

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.dm.filemanager.core.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 指纹：主钥匙用手机安全芯片里的钥匙锁住，只有指纹验证通过才能解开。重新录指纹后会失效，要用密码再开一次。 */
object Finger {
    private const val NAME = "dm_private"
    private fun sp(c: Context) = c.getSharedPreferences("finger", Context.MODE_PRIVATE)
    fun can(c: Context) = Build.VERSION.SDK_INT >= 28 && (if (Build.VERSION.SDK_INT >= 30) c.getSystemService(android.hardware.biometrics.BiometricManager::class.java)?.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) == 0
        else @Suppress("DEPRECATION") c.getSystemService(android.hardware.fingerprint.FingerprintManager::class.java)?.let { it.isHardwareDetected && it.hasEnrolledFingerprints() } == true)
    fun on(c: Context) = sp(c).contains("key")
    fun off(c: Context) { sp(c).edit().clear().apply(); runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(NAME) } }
    private fun ask(a: Activity, cipher: Cipher, title: String, fail: (String?) -> Unit, ok: (Cipher) -> Unit) { if (Build.VERSION.SDK_INT < 28) return
        BiometricPrompt.Builder(a).setTitle(title).setNegativeButton("用密码", a.mainExecutor) { _, _ -> fail(null) }.build().authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { val x = r.cryptoObject?.cipher; if (x != null) ok(x) else fail("指纹验证失败") }
            override fun onAuthenticationError(code: Int, s: CharSequence?) = fail(if (code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) null else s?.toString()) }) }
    fun enable(a: Activity, master: ByteArray, done: (String?) -> Unit) = try {
        val g = KeyGenerator.getInstance("AES", "AndroidKeyStore"); g.init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).build())
        val x = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, g.generateKey()) }
        ask(a, x, "验证指纹", { done(it ?: "没有开启") }) { c -> try { val e = c.doFinal(master); sp(a).edit().putString("key", Base64.encodeToString(e, 2)).putString("iv", Base64.encodeToString(c.iv, 2)).apply(); done(null) } catch (e: Exception) { Log.add("开启指纹", e); done("开启失败") } }
    } catch (e: Exception) { Log.add("开启指纹", e); done("这台手机开启不了指纹") }
    fun open(a: Activity, fail: (String?) -> Unit, ok: (ByteArray) -> Unit) { try {
        val k = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(NAME, null) as SecretKey; val x = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, Base64.decode(sp(a).getString("iv", ""), 2))) }
        ask(a, x, "打开私密文件夹", fail) { c -> try { ok(c.doFinal(Base64.decode(sp(a).getString("key", ""), 2))) } catch (e: Exception) { Log.add("指纹打开", e); fail("指纹打不开，请用密码") } }
    } catch (e: Exception) { off(a); fail("指纹有变化，请先用密码打开，再重新开启指纹") } }
}
