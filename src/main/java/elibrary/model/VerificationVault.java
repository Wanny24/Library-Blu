package elibrary.model;

import elibrary.model.Library.Verification;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class VerificationVault {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Path aesKeyFile;
    private final Path hmacKeyFile;
    private final String configuredAesKey;
    private final String configuredHmacKey;
    private final SecureRandom random = new SecureRandom();
    private SecretKey aesKey;
    private SecretKey hmacKey;

    VerificationVault(Path libraryFile) {
        this(libraryFile, "", "");
    }

    VerificationVault(Path libraryFile, String configuredAesKey, String configuredHmacKey) {
        Path absolute = libraryFile.toAbsolutePath();
        this.aesKeyFile = absolute.resolveSibling(libraryFile.getFileName() + ".verification.key");
        this.hmacKeyFile = absolute.resolveSibling(libraryFile.getFileName() + ".verification.hmac.key");
        this.configuredAesKey = configuredAesKey == null ? "" : configuredAesKey.trim();
        this.configuredHmacKey = configuredHmacKey == null ? "" : configuredHmacKey.trim();
    }

    byte[] encryptBytes(String member, Verification verification, boolean mayCreateKey) throws IOException {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, nonce, member, verification.requestId(), mayCreateKey);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(buffer)) {
                data.writeUTF(verification.nik());
                data.writeUTF(verification.address());
                data.writeUTF(verification.contactName());
                data.writeUTF(verification.contactPhone());
            }
            byte[] encrypted = cipher.doFinal(buffer.toByteArray());
            return ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
        } catch (GeneralSecurityException e) {
            throw new IOException("Data verifikasi gagal dienkripsi.", e);
        }
    }

    Verification decryptBytes(String member, String requestId, byte[] bytes) throws IOException {
        try {
            if (bytes == null || bytes.length <= NONCE_BYTES + TAG_BITS / 8) {
                throw new IOException("Data verifikasi tidak lengkap.");
            }
            byte[] nonce = Arrays.copyOf(bytes, NONCE_BYTES);
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, nonce, member, requestId, false);
            try (DataInputStream data = new DataInputStream(
                    new ByteArrayInputStream(cipher.doFinal(bytes, NONCE_BYTES, bytes.length - NONCE_BYTES)))) {
                return new Verification(requestId, data.readUTF(), data.readUTF(), data.readUTF(), data.readUTF());
            }
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IOException("Data verifikasi gagal dibaca.", e);
        }
    }

    Verification decrypt(String member, String requestId, String base64Payload) throws IOException {
        try {
            return decryptBytes(member, requestId, Base64.getDecoder().decode(base64Payload));
        } catch (IllegalArgumentException e) {
            throw new IOException("Data verifikasi gagal dibaca.", e);
        }
    }

    byte[] nikFingerprint(String nik, boolean mayCreateKey) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacSecretKey(mayCreateKey));
            return mac.doFinal(nik.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IOException("Sidik NIK gagal dibuat.", e);
        }
    }

    private Cipher cipher(int mode, byte[] nonce, String member, String requestId, boolean mayCreateKey)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, aesSecretKey(mayCreateKey), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((member + ":" + requestId).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private SecretKey aesSecretKey(boolean mayCreate) throws IOException {
        if (aesKey == null) {
            aesKey = loadOrCreateKey(configuredAesKey, aesKeyFile, "AES", mayCreate);
        }
        return aesKey;
    }

    private SecretKey hmacSecretKey(boolean mayCreate) throws IOException {
        if (hmacKey == null) {
            hmacKey = loadOrCreateKey(configuredHmacKey, hmacKeyFile, "HmacSHA256", mayCreate);
        }
        return hmacKey;
    }

    private SecretKey loadOrCreateKey(String configured, Path keyFile, String algorithm, boolean mayCreate)
            throws IOException {
        if (!configured.isEmpty()) {
            byte[] decoded = decodeConfiguredKey(configured);
            try {
                if (decoded.length != KEY_BYTES) {
                    throw new IOException("Kunci verifikasi harus berukuran 32 byte.");
                }
                return new SecretKeySpec(decoded, algorithm);
            } finally {
                Arrays.fill(decoded, (byte) 0);
            }
        }
        if (keyFile.getParent() != null) {
            Files.createDirectories(keyFile.getParent());
        }
        if (mayCreate && Files.notExists(keyFile)) {
            byte[] generated = new byte[KEY_BYTES];
            random.nextBytes(generated);
            try {
                Files.write(keyFile, generated, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) {
                // Another process created the key first. Read that key below.
            } finally {
                Arrays.fill(generated, (byte) 0);
            }
        }
        byte[] stored = Files.readAllBytes(keyFile);
        try {
            if (stored.length != KEY_BYTES) {
                throw new IOException("Berkas kunci verifikasi tidak valid.");
            }
            return new SecretKeySpec(stored, algorithm);
        } finally {
            Arrays.fill(stored, (byte) 0);
        }
    }

    private static byte[] decodeConfiguredKey(String value) throws IOException {
        try {
            if (value.matches("[0-9a-fA-F]{64}")) {
                return HexFormat.of().parseHex(value);
            }
            return Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new IOException("Format kunci verifikasi tidak valid (gunakan 64 karakter hex atau Base64 32 byte).", e);
        }
    }
}
