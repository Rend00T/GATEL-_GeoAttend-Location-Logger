package com.gatel.app.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class PasswordHasher {
    public static final String ALGORITHM = "PBKDF2-HMAC-SHA256";
    public static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    public byte[] newSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return salt;
    }

    // PBKDF2 block 1 (32 bytes), using the platform HMAC primitive on API 24+.
    public byte[] derive(String password, byte[] salt, int iterations) {
        if (password.isEmpty() || iterations < 1 || iterations > 3_000_000) {
            throw new IllegalArgumentException("Invalid password parameters");
        }
        byte[] key = password.getBytes(StandardCharsets.UTF_8);
        byte[] block = Arrays.copyOf(salt, salt.length + 4);
        block[block.length - 1] = 1;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] value = mac.doFinal(block);
            byte[] result = value.clone();
            for (int i = 1; i < iterations; i++) {
                mac.update(value);
                mac.doFinal(value, 0);
                for (int j = 0; j < result.length; j++) result[j] ^= value[j];
            }
            Arrays.fill(value, (byte) 0);
            return result;
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Password hashing unavailable", failure);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public boolean matches(String password, byte[] salt, int iterations, byte[] expected) {
        if (password.isEmpty()) return false;
        byte[] actual = derive(password, salt, iterations);
        try { return MessageDigest.isEqual(actual, expected); }
        finally { Arrays.fill(actual, (byte) 0); }
    }
}