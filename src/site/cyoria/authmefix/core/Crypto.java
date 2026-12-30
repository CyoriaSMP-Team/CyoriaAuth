/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class Crypto {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final byte[] key;

    public Crypto(byte[] key) {
        this.key = key.length == 32 ? key : Crypto.random(32);
    }

    public String encrypt(byte[] value) {
        try {
            byte[] iv = Crypto.random(12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(1, (Key)new SecretKeySpec(this.key, "AES"), new GCMParameterSpec(128, iv));
            byte[] body = c.doFinal(value);
            byte[] out = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(body, 0, out, iv.length, body.length);
            return Base64.getEncoder().encodeToString(out);
        }
        catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public byte[] decrypt(String text) {
        try {
            byte[] all = Base64.getDecoder().decode(text);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(2, (Key)new SecretKeySpec(this.key, "AES"), new GCMParameterSpec(128, all, 0, 12));
            return c.doFinal(all, 12, all.length - 12);
        }
        catch (Exception e) {
            throw new IllegalArgumentException("Unable to decrypt stored secret", e);
        }
    }

    public String hash(String value) {
        return Base64.getEncoder().encodeToString(Crypto.sha256(value.getBytes(StandardCharsets.UTF_8)));
    }

    public String randomCode(int length) {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < length; ++i) {
            s.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return s.toString();
    }

    public static byte[] random(int n) {
        byte[] b = new byte[n];
        RANDOM.nextBytes(b);
        return b;
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        }
        catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String base32(byte[] bytes) {
        char[] a = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
        StringBuilder out = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte x : bytes) {
            buffer = buffer << 8 | x & 0xFF;
            bits += 8;
            while (bits >= 5) {
                out.append(a[buffer >> (bits -= 5) & 0x1F]);
            }
        }
        if (bits > 0) {
            out.append(a[buffer << 5 - bits & 0x1F]);
        }
        return out.toString();
    }

    public static byte[] fromBase32(String text) {
        int buffer = 0;
        int bits = 0;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (char ch : text.replace("=", "").toUpperCase().toCharArray()) {
            int v = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(ch);
            if (v < 0) continue;
            buffer = buffer << 5 | v;
            if ((bits += 5) < 8) continue;
            out.write(buffer >> (bits -= 8) & 0xFF);
        }
        return out.toByteArray();
    }

    public static boolean totp(String secret, String code) {
        try {
            long counter = System.currentTimeMillis() / 30000L;
            for (long c = counter - 1L; c <= counter + 1L; ++c) {
                if (!String.format("%06d", Crypto.hotp(Crypto.fromBase32(secret), c)).equals(code)) continue;
                return true;
            }
            return false;
        }
        catch (Exception e) {
            return false;
        }
    }

    private static int hotp(byte[] key, long counter) throws Exception {
        byte[] b = new byte[8];
        for (int i = 7; i >= 0; --i) {
            b[i] = (byte)counter;
            counter >>>= 8;
        }
        Mac m = Mac.getInstance("HmacSHA1");
        m.init(new SecretKeySpec(key, "HmacSHA1"));
        byte[] h = m.doFinal(b);
        int o = h[h.length - 1] & 0xF;
        int v = (h[o] & 0x7F) << 24 | (h[o + 1] & 0xFF) << 16 | (h[o + 2] & 0xFF) << 8 | h[o + 3] & 0xFF;
        return v % 1000000;
    }
}

