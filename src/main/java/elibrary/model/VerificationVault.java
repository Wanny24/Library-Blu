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
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class VerificationVault {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Path keyFile;
    private final SecureRandom random = new SecureRandom();
    private SecretKey secretKey;

    VerificationVault(Path libraryFile) {
        keyFile = libraryFile.toAbsolutePath().resolveSibling(libraryFile.getFileName() + ".verification.key");
    }

    String encrypt(String member, Verification verification, boolean mayCreateKey) throws IOException {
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
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IOException("Data verifikasi gagal dienkripsi.", e);
        }
    }

    Verification decrypt(String member, String requestId, String payload) throws IOException {
        try {
            byte[] bytes = Base64.getDecoder().decode(payload);
            if (bytes.length <= NONCE_BYTES + TAG_BITS / 8) {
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

    private Cipher cipher(int mode, byte[] nonce, String member, String requestId, boolean mayCreateKey)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key(mayCreateKey), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((member + ":" + requestId).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private SecretKey key(boolean mayCreate) throws IOException {
        if (secretKey != null) {
            return secretKey;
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
            secretKey = new SecretKeySpec(stored, "AES");
            return secretKey;
        } finally {
            Arrays.fill(stored, (byte) 0);
        }
    }
}
