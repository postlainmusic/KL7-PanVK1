package com.postlain.framework;

import android.content.Context;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.File;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * App-scoped Android Keystore AES-256-GCM data at rest.
 * Real implementation uses OS managed non-exportable key. No user passwords,
 * credentials or plaintext cache. Requires Android SDK >= 23.
 * Multi-process callers must coordinate their own transactions.
 */
public final class PostlainSecureStore {
    private static final String KEY_ALIAS = "postlain.framework.private.v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private final Context app;
    public PostlainSecureStore(Context context) {
        if (context == null) throw new IllegalArgumentException();
        app = context.getApplicationContext();
    }
    private SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        KeyStore.Entry entry = store.getEntry(KEY_ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry)
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        KeyGenerator generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return generator.generateKey();
    }
    private static String safeName(String name) {
        if (name == null || !name.matches("[a-zA-Z0-9_.-]{1,64}"))
            throw new IllegalArgumentException("Invalid key");
        return name;
    }
    public void write(String name, byte[] plaintext) throws Exception {
        name = safeName(name);
        if (plaintext == null || plaintext.length > 65536)
            throw new IllegalArgumentException("Invalid payload");
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IllegalStateException("Unexpected GCM nonce");
        byte[] ciphertext = cipher.doFinal(plaintext);
        byte[] encoded = new byte[1 + iv.length + ciphertext.length];
        encoded[0] = 1;
        System.arraycopy(iv, 0, encoded, 1, iv.length);
        System.arraycopy(ciphertext, 0, encoded, 1 + iv.length, ciphertext.length);
        File dir = new File(app.getNoBackupFilesDir(), "postlain_secure");
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Storage unavailable");
        File temp = File.createTempFile("pending-", ".tmp", dir);
        try {
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(temp)) {
                stream.write(encoded);
                stream.getFD().sync();
            }
            File target = new File(dir, name);
            if (!temp.renameTo(target)) throw new IllegalStateException("Atomic rename failed");
        } finally { if (temp.exists()) temp.delete(); }
        Arrays.fill(encoded, (byte)0);
    }
    public byte[] read(String name) throws Exception {
        name = safeName(name);
        File target = new File(new File(app.getNoBackupFilesDir(), "postlain_secure"), name);
        if (!target.isFile()) return null;
        if (target.length() < 30 || target.length() > 65565)
            throw new SecurityException("Corrupt secure file");
        byte[] encoded;
        try (java.io.FileInputStream stream = new java.io.FileInputStream(target)) {
            encoded = new byte[(int)target.length()];
            int p = 0;
            while (p < encoded.length) {
                int n = stream.read(encoded, p, encoded.length-p);
                if (n < 0) throw new java.io.EOFException("Incomplete secure file");
                p += n;
            }
        }
        if (encoded[0] != 1) throw new SecurityException("Unsupported format");
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128,
                     Arrays.copyOfRange(encoded, 1, 13)));
        cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        try { return cipher.doFinal(encoded, 13, encoded.length-13); }
        finally { Arrays.fill(encoded, (byte)0); }
    }
    public boolean delete(String name) {
        name = safeName(name);
        return new File(new File(app.getNoBackupFilesDir(), "postlain_secure"), name).delete();
    }
}
