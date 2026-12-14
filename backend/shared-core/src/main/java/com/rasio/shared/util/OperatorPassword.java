package com.rasio.shared.util;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class OperatorPassword {
    private static final int ROUNDS = 600_000;
    public static final String PREFIX = "pbkdf2-sha256$600000$";

    private OperatorPassword() {}

    public static boolean matches(String password, String encoded) {
        if (password == null || password.length() > 128 || encoded == null || !encoded.startsWith(PREFIX)) return false;
        String[] fields = encoded.substring(PREFIX.length()).split("\\$", -1);
        if (fields.length != 2 || fields[0].length() != 24 || fields[1].length() != 44) return false;
        PBEKeySpec spec = null;
        try {
            byte[] salt = Base64.getDecoder().decode(fields[0]);
            byte[] expected = Base64.getDecoder().decode(fields[1]);
            if (salt.length != 16 || expected.length != 32) return false;
            spec = new PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 unavailable", e);
        } finally {
            if (spec != null) spec.clearPassword();
        }
    }
}
