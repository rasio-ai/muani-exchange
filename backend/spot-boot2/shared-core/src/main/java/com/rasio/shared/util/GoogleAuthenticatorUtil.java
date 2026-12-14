package com.rasio.shared.util;

import org.apache.commons.codec.binary.Base32;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

public class GoogleAuthenticatorUtil {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String generateSecretKey() {
        byte[] seed = new byte[20];
        RANDOM.nextBytes(seed);
        return new Base32().encodeToString(seed);
    }

    public static String getQRBarcodeURL(String user, String issuer, String secret) {
        return UriComponentsBuilder.newInstance().scheme("otpauth").host("totp")
                .pathSegment(user + "@" + issuer).queryParam("secret", secret).build().encode().toUriString();
    }

    public boolean check_code(String secret, long code, long timeMsec) {
        if (secret == null || !secret.matches("[A-Z2-7]{16,64}") || code < 0 || code >= 1_000_000) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(new Base32().decode(secret), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(timeMsec / 30_000L).array());
            int offset = hash[hash.length - 1] & 0xF;
            return (ByteBuffer.wrap(hash).getInt(offset) & 0x7fffffff) % 1_000_000 == code;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
