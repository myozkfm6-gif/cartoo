package io.github.artcraftandroid.tooncraft.velro.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * تشفير مفاتيح API بمفتاح AES داخل Android Keystore: المفتاح السري لا يغادر مخزن النظام، والقيمة
 * المخزنة في التفضيلات نص مشفر لا يُقرأ خارج هذا الجهاز وهذا التطبيق. لا يُسجَّل شيء هنا.
 */
object SecretStore {
    private const val ALIAS = "velro_api_keys_v1"
    private const val PREFIX = "v1:"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    /** النص الأصلي، أو فارغ إن تعذر فك التشفير (مثلاً بعد استعادة نسخة احتياطية على جهاز آخر). */
    fun decrypt(stored: String): String {
        if (!stored.startsWith(PREFIX)) return ""
        return runCatching {
            val (iv, body) = stored.removePrefix(PREFIX).split(':', limit = 2)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(body, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrDefault("")
    }

    /** للعرض فقط: «sk-a…9f» ولا يكشف أكثر من 4 أحرف. */
    fun mask(k: String): String = when {
        k.isBlank() -> ""
        k.length <= 8 -> "••••"
        else -> k.take(3) + "…" + k.takeLast(2)
    }
}
