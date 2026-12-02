package net.ynno.ynnochat.data

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.CleartextKeysetHandle
import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.JsonKeysetReader
import com.google.crypto.tink.JsonKeysetWriter
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadKeyTemplates
import com.google.crypto.tink.config.TinkConfig
import com.google.crypto.tink.hybrid.HybridKeyTemplates
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * E2EE для личных чатов.
 *
 * Схема:
 *  - у устройства есть долговременная пара ключей Tink (ECIES P-256);
 *    приватная часть хранится в Android Keystore и не покидает телефон;
 *  - на каждый чат генерируется случайный 256-битный ключ;
 *  - ключ чата оборачивается публичными ключами обоих участников и хранится
 *    на сервере только в зашифрованном виде;
 *  - сообщения шифруются AES-256-GCM ключом чата.
 *
 * Ограничения MVP: одно устройство на аккаунт, без forward secrecy.
 * Переустановка приложения создаёт новый ключ устройства — старые
 * зашифрованные сообщения станут нечитаемыми (это ожидаемо).
 */
class CryptoManager(context: Context) {

    data class ChatKey(val key: ByteArray, val version: Long)

    private val appContext = context.applicationContext
    private val random = SecureRandom()
    private val cache = ConcurrentHashMap<Long, ChatKey>()

    private val keyset: KeysetHandle by lazy { loadKeyset() }

    init {
        runCatching { TinkConfig.register() }
    }

    private fun loadKeyset(): KeysetHandle =
        AndroidKeysetManager.Builder()
            .withSharedPref(appContext, KEYSET_NAME, PREFS_NAME)
            .withKeyTemplate(HybridKeyTemplates.ECIES_P256_HKDF_HMAC_SHA256_AES128_GCM)
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle

    /** Публичный keyset в JSON — его можно отдавать серверу и собеседникам. */
    fun publicKeyJson(): String {
        val out = ByteArrayOutputStream()
        CleartextKeysetHandle.write(keyset.publicKeysetHandle, JsonKeysetWriter.withOutputStream(out))
        // Tink добавляет перевод строки в конец. Сервер его обрезает, поэтому
        // без trim локальный ключ и ключ с сервера давали бы разные отпечатки.
        return out.toString("UTF-8").trim()
    }

    /** Оборачивает ключ чата публичным ключом получателя. */
    fun wrapKey(rawKey: ByteArray, recipientPublicJson: String): String? = runCatching {
        val publicHandle = CleartextKeysetHandle.read(JsonKeysetReader.withString(recipientPublicJson))
        val encryptor = publicHandle.getPrimitive(HybridEncrypt::class.java)
        Base64.encodeToString(encryptor.encrypt(rawKey, null), Base64.NO_WRAP)
    }.getOrNull()

    /** Разворачивает ключ чата своим приватным ключом. */
    fun unwrapKey(wrappedBase64: String): ByteArray? = runCatching {
        val decryptor = keyset.getPrimitive(HybridDecrypt::class.java)
        decryptor.decrypt(Base64.decode(wrappedBase64, Base64.NO_WRAP), null)
    }.getOrNull()

    fun newChatKey(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun cached(chatId: Long): ChatKey? = cache[chatId]

    fun cache(chatId: Long, key: ByteArray, version: Long) {
        cache[chatId] = ChatKey(key, version)
    }

    fun clearCache() {
        cache.clear()
    }

    /** AES-256-GCM: base64(версия || iv(12) || ciphertext+tag). */
    fun encrypt(key: ByteArray, plaintext: String): String {
        val iv = ByteArray(IV_SIZE).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val body = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(1 + IV_SIZE + body.size)
        payload[0] = VERSION
        iv.copyInto(payload, 1)
        body.copyInto(payload, 1 + IV_SIZE)
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(key: ByteArray, payloadBase64: String): String? = runCatching {
        val payload = Base64.decode(payloadBase64, Base64.NO_WRAP)
        require(payload.size > 1 + IV_SIZE + 16)
        require(payload[0] == VERSION)
        val iv = payload.copyOfRange(1, 1 + IV_SIZE)
        val body = payload.copyOfRange(1 + IV_SIZE, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        String(cipher.doFinal(body), Charsets.UTF_8)
    }.getOrNull()

    // ── Медиа: потоковое шифрование кусками ─────────────────────────────────
    // Файл режется на куски по 512 КиБ. Каждый кусок шифруется AES-256-GCM
    // ключом чата; номер куска идёт в nonce и в AAD, поэтому перестановка
    // или удаление кусков ломает расшифровку. Тег GCM добавляет 16 байт.

    fun mediaChunkCount(plainSize: Long): Int =
        if (plainSize <= 0) 0 else (((plainSize - 1) / MEDIA_CHUNK) + 1).toInt()

    fun encryptedMediaSize(plainSize: Long): Long =
        plainSize + 16L * mediaChunkCount(plainSize)

    fun encryptMediaChunk(key: ByteArray, index: Long, plain: ByteArray, length: Int): ByteArray {
        val nonce = mediaNonce(index)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(nonce.copyOf(8))
        return cipher.doFinal(plain, 0, length)
    }

    fun decryptMediaChunk(key: ByteArray, index: Long, cipherText: ByteArray): ByteArray {
        val nonce = mediaNonce(index)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(nonce.copyOf(8))
        return cipher.doFinal(cipherText)
    }

    private fun mediaNonce(index: Long): ByteArray {
        val nonce = ByteArray(IV_SIZE)
        var value = index
        for (position in 7 downTo 0) {
            nonce[position] = (value and 0xFF).toByte()
            value = value ushr 8
        }
        return nonce
    }

    // ── Локальный кэш сообщений ─────────────────────────────────────────────
    // Тексты в локальной БД тоже шифруются: ключ AES-256-GCM живёт в Keystore.

    private val localKeyset: KeysetHandle by lazy { loadLocalKeyset() }
    private val localAead: Aead by lazy { localKeyset.getPrimitive(Aead::class.java) }

    private fun loadLocalKeyset(): KeysetHandle =
        AndroidKeysetManager.Builder()
            .withSharedPref(appContext, LOCAL_KEYSET_NAME, PREFS_NAME)
            .withKeyTemplate(AeadKeyTemplates.AES256_GCM)
            .withMasterKeyUri(LOCAL_MASTER_KEY_URI)
            .build()
            .keysetHandle

    fun sealLocal(plaintext: String): String = Base64.encodeToString(
        localAead.encrypt(plaintext.toByteArray(Charsets.UTF_8), LOCAL_AAD),
        Base64.NO_WRAP,
    )

    fun openLocal(sealedBase64: String): String? = runCatching {
        String(
            localAead.decrypt(Base64.decode(sealedBase64, Base64.NO_WRAP), LOCAL_AAD),
            Charsets.UTF_8,
        )
    }.getOrNull()

    /**
     * «Код безопасности» — SHA-256 от публичных ключей обоих участников в
     * стабильном порядке. Сравниваем именно материал ключей, а не JSON:
     * пробелы, переводы строк и порядок полей не должны влиять на код.
     */
    fun safetyNumber(firstPublicKey: String, secondPublicKey: String): String {
        val ordered = listOf(keyMaterial(firstPublicKey), keyMaterial(secondPublicKey)).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${ordered[0]}\n${ordered[1]}".toByteArray(Charsets.UTF_8))
        val digits = java.math.BigInteger(1, digest)
            .mod(java.math.BigInteger.TEN.pow(60))
            .toString()
            .padStart(60, '0')
        return digits.chunked(5).joinToString(" ")
    }

    /** Совпадают ли два публичных ключа по содержимому, без учёта форматирования. */
    fun samePublicKey(first: String, second: String): Boolean =
        keyMaterial(first) == keyMaterial(second)

    /**
     * Достаёт из keyset JSON сами публичные ключи (typeUrl + value). Так
     * отпечаток не зависит от пробелов, порядка полей и keyId.
     */
    private fun keyMaterial(publicKeyJson: String): String {
        val trimmed = publicKeyJson.trim()
        val root = runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(trimmed).jsonObject
        }.getOrNull() ?: return trimmed
        val keys = root["key"]?.jsonArray ?: return trimmed
        val parts = keys.mapNotNull { element ->
            val keyData = element.jsonObject["keyData"]?.jsonObject ?: return@mapNotNull null
            val typeUrl = keyData["typeUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val value = keyData["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (value.isEmpty()) null else "$typeUrl:$value"
        }
        return if (parts.isEmpty()) trimmed else parts.sorted().joinToString("\n")
    }

    companion object {
        const val KEYSET_NAME = "ynnochat_e2ee_keyset"
        const val LOCAL_KEYSET_NAME = "ynnochat_local_keyset"
        const val PREFS_NAME = "ynnochat_e2ee_prefs"
        const val MASTER_KEY_URI = "android-keystore://ynnochat_e2ee_master"
        const val LOCAL_MASTER_KEY_URI = "android-keystore://ynnochat_local_master"
        val LOCAL_AAD = "ynnochat-local-messages".toByteArray(Charsets.UTF_8)
        const val IV_SIZE = 12
        const val VERSION: Byte = 1
        const val MEDIA_CHUNK = 512 * 1024
    }
}
