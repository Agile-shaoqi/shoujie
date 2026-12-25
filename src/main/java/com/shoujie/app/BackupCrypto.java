package com.shoujie.app;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Password protected wrapper around the normal backup ZIP. Streaming, so large proof files are safe. */
public final class BackupCrypto {
    private static final byte[] MAGIC = "SJBK1".getBytes();
    private static final int ITERATIONS = 120000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;

    private BackupCrypto() {
    }

    public static void encrypt(InputStream plain, OutputStream target, String password) throws Exception {
        if (password == null || password.isEmpty()) throw new IOException(Lang.t("密码不能为空"));
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(salt);
        random.nextBytes(iv);
        SecretKey key = derive(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        DataOutputStream header = new DataOutputStream(target);
        header.write(MAGIC);
        header.writeInt(salt.length);
        header.write(salt);
        header.writeInt(iv.length);
        header.write(iv);
        header.flush();
        CipherOutputStream out = new CipherOutputStream(target, cipher);
        try {
            copy(plain, out);
            out.flush();
        } finally {
            out.close();
        }
    }

    public static void decrypt(InputStream source, OutputStream target, String password) throws Exception {
        if (password == null || password.isEmpty()) throw new IOException(Lang.t("密码不能为空"));
        DataInputStream header = new DataInputStream(source);
        byte[] magic = new byte[MAGIC.length];
        header.readFully(magic);
        if (!Arrays.equals(MAGIC, magic)) throw new IOException(Lang.t("这不是守界加密备份文件"));
        int saltLen = header.readInt();
        if (saltLen < 8 || saltLen > 64) throw new IOException(Lang.t("加密备份文件已损坏"));
        byte[] salt = new byte[saltLen];
        header.readFully(salt);
        int ivLen = header.readInt();
        if (ivLen < 8 || ivLen > 32) throw new IOException(Lang.t("加密备份文件已损坏"));
        byte[] iv = new byte[ivLen];
        header.readFully(iv);
        SecretKey key = derive(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        try {
            CipherInputStream in = new CipherInputStream(source, cipher);
            copy(in, target);
            in.close();
        } catch (IOException e) {
            String m = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            if (m.contains("tag") || m.contains("mac") || m.contains("bad") || m.contains("padding")) {
                throw new IOException(Lang.t("密码错误或加密备份文件已损坏"), e);
            }
            throw e;
        }
    }

    private static SecretKey derive(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
        byte[] key = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(key, "AES");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }
}
