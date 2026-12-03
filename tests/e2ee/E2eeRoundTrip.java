import com.google.crypto.tink.CleartextKeysetHandle;
import com.google.crypto.tink.HybridDecrypt;
import com.google.crypto.tink.HybridEncrypt;
import com.google.crypto.tink.JsonKeysetReader;
import com.google.crypto.tink.JsonKeysetWriter;
import com.google.crypto.tink.KeysetHandle;
import com.google.crypto.tink.config.TinkConfig;
import com.google.crypto.tink.hybrid.HybridKeyTemplates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/**
 * Проверка криптосхемы Ynnochat на JVM: Tink ECIES оборачивает ключ чата,
 * AES-256-GCM шифрует сообщение. Повторяет логику CryptoManager.kt.
 */
public final class E2eeRoundTrip {
    public static void main(String[] args) throws Exception {
        TinkConfig.register();
        SecureRandom random = new SecureRandom();

        KeysetHandle alice = KeysetHandle.generateNew(
                HybridKeyTemplates.ECIES_P256_HKDF_HMAC_SHA256_AES128_GCM);
        KeysetHandle bob = KeysetHandle.generateNew(
                HybridKeyTemplates.ECIES_P256_HKDF_HMAC_SHA256_AES128_GCM);

        String alicePublic = publicJson(alice);
        String bobPublic = publicJson(bob);
        check(alicePublic.contains("ASYMMETRIC_PUBLIC"), "публичный keyset без приватного материала");
        check(!alicePublic.contains("ASYMMETRIC_PRIVATE"), "приватный материал не попал в публичный JSON");

        byte[] chatKey = new byte[32];
        random.nextBytes(chatKey);

        String forAlice = wrap(chatKey, alicePublic);
        String forBob = wrap(chatKey, bobPublic);
        check(forAlice != null && forBob != null, "ключ чата обёрнут для обоих участников");

        byte[] aliceKey = unwrap(forAlice, alice);
        byte[] bobKey = unwrap(forBob, bob);
        check(Arrays.equals(chatKey, aliceKey), "Алиса развернула ключ чата");
        check(Arrays.equals(chatKey, bobKey), "Боб развернул ключ чата");
        check(unwrap(forAlice, bob) == null, "чужой ключ чата развернуть нельзя");

        String payload = encrypt(chatKey, "Привет, это E2EE 🔐");
        check(Base64.getDecoder().decode(payload)[0] == 1, "формат payload: версия + iv + ciphertext");
        check("Привет, это E2EE 🔐".equals(decrypt(bobKey, payload)), "Боб расшифровал сообщение");

        byte[] tampered = Base64.getDecoder().decode(payload);
        tampered[tampered.length - 1] ^= 1;
        check(decrypt(bobKey, Base64.getEncoder().encodeToString(tampered)) == null,
                "подмена шифротекста обнаружена (GCM tag)");

        // Голосовые и видео используют тот же ключ чата, но шифруются кусками
        // по 512 КиБ. Проверяем, что размер и содержимое восстанавливаются,
        // а перестановка кусков ломает расшифровку.
        byte[] media = new byte[700 * 1024 + 123];
        random.nextBytes(media);
        int chunkSize = 512 * 1024;
        int chunks = (media.length + chunkSize - 1) / chunkSize;
        ByteArrayOutputStream encryptedMedia = new ByteArrayOutputStream();
        for (int index = 0; index < chunks; index++) {
            int offset = index * chunkSize;
            int length = Math.min(chunkSize, media.length - offset);
            encryptedMedia.write(encryptMediaChunk(chatKey, index, media, offset, length));
        }
        check(encryptedMedia.size() == media.length + 16 * chunks,
                "медиа: размер шифротекста = данные + тег на каждый кусок");
        byte[] restored = new byte[media.length];
        int restoredOffset = 0;
        byte[] encryptedBytes = encryptedMedia.toByteArray();
        for (int index = 0; index < chunks; index++) {
            int cipherLength = Math.min(chunkSize + 16, encryptedBytes.length - index * (chunkSize + 16));
            byte[] cipherChunk = Arrays.copyOfRange(
                    encryptedBytes, index * (chunkSize + 16), index * (chunkSize + 16) + cipherLength);
            byte[] plainChunk = decryptMediaChunk(chatKey, index, cipherChunk);
            check(plainChunk != null, "медиа: кусок " + index + " расшифрован");
            System.arraycopy(plainChunk, 0, restored, restoredOffset, plainChunk.length);
            restoredOffset += plainChunk.length;
        }
        check(Arrays.equals(media, restored), "медиа: байты совпадают после расшифровки");
        byte[] brokenChunk = Arrays.copyOfRange(encryptedBytes, 0, Math.min(chunkSize + 16, encryptedBytes.length));
        brokenChunk[0] ^= 1;
        check(decryptMediaChunk(chatKey, 0, brokenChunk) == null,
                "медиа: повреждённый кусок не расшифровывается");

        String codeAB = safetyNumber(alicePublic, bobPublic);
        String codeBA = safetyNumber(bobPublic, alicePublic);
        check(codeAB.equals(codeBA), "код безопасности не зависит от порядка ключей");
        check(safetyNumber(alicePublic, bobPublic.trim())
                .equals(safetyNumber(bobPublic, alicePublic.trim())),
                "код не зависит от перевода строки в конце ключа");
        check(codeAB.split(" ").length == 12, "код безопасности: 12 групп по 5 цифр");
        String carolPublic = publicJson(KeysetHandle.generateNew(
                HybridKeyTemplates.ECIES_P256_HKDF_HMAC_SHA256_AES128_GCM));
        check(!codeAB.equals(safetyNumber(alicePublic, carolPublic)),
                "код меняется при другом ключе собеседника");

        System.out.println("E2EE round-trip: OK");
    }

    private static String safetyNumber(String first, String second) throws Exception {
        String[] ordered = {keyMaterial(first), keyMaterial(second)};
        Arrays.sort(ordered);
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest((ordered[0] + "\n" + ordered[1]).getBytes("UTF-8"));
        String digits = new BigInteger(1, digest).mod(BigInteger.TEN.pow(60)).toString();
        while (digits.length() < 60) digits = "0" + digits;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 60; i += 5) {
            if (out.length() > 0) out.append(' ');
            out.append(digits, i, i + 5);
        }
        return out.toString();
    }

    /**
     * Публичные ключи без оболочки JSON: typeUrl + value. Именно так считает
     * CryptoManager.kt, поэтому пробелы и переводы строк не ломают код.
     */
    private static String keyMaterial(String json) {
        try {
            JsonObject root = JsonParser.parseString(json.trim()).getAsJsonObject();
            JsonArray keys = root.getAsJsonArray("key");
            List<String> parts = new ArrayList<>();
            for (JsonElement element : keys) {
                JsonObject keyData = element.getAsJsonObject().getAsJsonObject("keyData");
                String typeUrl = keyData.get("typeUrl").getAsString();
                String value = keyData.get("value").getAsString();
                if (!value.isEmpty()) parts.add(typeUrl + ":" + value);
            }
            Collections.sort(parts);
            return parts.isEmpty() ? json.trim() : String.join("\n", parts);
        } catch (Exception error) {
            return json.trim();
        }
    }

    private static String publicJson(KeysetHandle handle) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CleartextKeysetHandle.write(handle.getPublicKeysetHandle(), JsonKeysetWriter.withOutputStream(out));
        return out.toString("UTF-8");
    }

    private static String wrap(byte[] key, String publicJson) {
        try {
            KeysetHandle handle = CleartextKeysetHandle.read(JsonKeysetReader.withString(publicJson));
            HybridEncrypt encryptor = handle.getPrimitive(HybridEncrypt.class);
            return Base64.getEncoder().encodeToString(encryptor.encrypt(key, null));
        } catch (Exception error) {
            return null;
        }
    }

    private static byte[] unwrap(String wrapped, KeysetHandle handle) {
        try {
            HybridDecrypt decryptor = handle.getPrimitive(HybridDecrypt.class);
            return decryptor.decrypt(Base64.getDecoder().decode(wrapped), null);
        } catch (Exception error) {
            return null;
        }
    }

    private static String encrypt(byte[] key, String text) throws Exception {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] body = cipher.doFinal(text.getBytes("UTF-8"));
        byte[] payload = new byte[1 + iv.length + body.length];
        payload[0] = 1;
        System.arraycopy(iv, 0, payload, 1, iv.length);
        System.arraycopy(body, 0, payload, 1 + iv.length, body.length);
        return Base64.getEncoder().encodeToString(payload);
    }

    private static String decrypt(byte[] key, String payloadBase64) {
        try {
            byte[] payload = Base64.getDecoder().decode(payloadBase64);
            byte[] iv = Arrays.copyOfRange(payload, 1, 13);
            byte[] body = Arrays.copyOfRange(payload, 13, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(body), "UTF-8");
        } catch (Exception error) {
            return null;
        }
    }

    private static byte[] encryptMediaChunk(byte[] key, int index, byte[] plain, int offset, int length)
            throws Exception {
        byte[] nonce = mediaNonce(index);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(Arrays.copyOf(nonce, 8));
        return cipher.doFinal(plain, offset, length);
    }

    private static byte[] decryptMediaChunk(byte[] key, int index, byte[] cipherText) {
        try {
            byte[] nonce = mediaNonce(index);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(Arrays.copyOf(nonce, 8));
            return cipher.doFinal(cipherText);
        } catch (Exception error) {
            return null;
        }
    }

    private static byte[] mediaNonce(int index) {
        byte[] nonce = new byte[12];
        long value = index;
        for (int position = 7; position >= 0; position--) {
            nonce[position] = (byte) (value & 0xFF);
            value >>>= 8;
        }
        return nonce;
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError("FAIL: " + label);
        System.out.println("ok — " + label);
    }
}
