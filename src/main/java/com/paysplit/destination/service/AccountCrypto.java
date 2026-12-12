package com.paysplit.destination.service;

import com.paysplit.config.SecurityProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encryption at rest for bank account numbers.
 *  - AES-256-GCM with a random 12-byte IV per value: confidentiality plus tamper detection.
 *    Stored as base64(version byte | iv | ciphertext+tag).
 *  - A keyed HMAC-SHA256 "blind index" of bank code + number, so duplicates can be detected
 *    without decrypting and without the hash being reversible by brute force (the key is secret).
 * Both keys are derived from ACCOUNT_ENCRYPTION_KEY (base64, 32 bytes).
 */
@Component
public class AccountCrypto {
    private static final byte VERSION = 1;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final SecretKey encryptionKey;
    private final SecretKey hashKey;
    private final SecureRandom random = new SecureRandom();

    public AccountCrypto(SecurityProperties props) {
        String configured = props.accountEncryptionKey();
        if (configured == null || configured.isBlank()) {
            throw new IllegalStateException("ACCOUNT_ENCRYPTION_KEY must be set (base64 of 32 random bytes)");
        }
        byte[] master = Base64.getDecoder().decode(configured.trim());
        if (master.length != 32) {
            throw new IllegalStateException("ACCOUNT_ENCRYPTION_KEY must decode to exactly 32 bytes");
        }
        this.encryptionKey = new SecretKeySpec(derive(master, "paysplit-account-encryption"), "AES");
        this.hashKey = new SecretKeySpec(derive(master, "paysplit-account-blind-index"), "HmacSHA256");
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(1 + iv.length + ct.length)
                    .put(VERSION).put(iv).put(ct).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    public String decrypt(String stored) {
        try {
            ByteBuffer buf = ByteBuffer.wrap(Base64.getDecoder().decode(stored));
            if (buf.get() != VERSION) {
                throw new IllegalStateException("Unknown ciphertext version");
            }
            byte[] iv = new byte[IV_BYTES];
            buf.get(iv);
            byte[] ct = new byte[buf.remaining()];
            buf.get(ct);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Decryption failed (wrong key or tampered data)", e);
        }
    }

    public String blindIndex(String institutionCode, String accountNumber) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal((institutionCode + ":" + accountNumber)
                    .getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String mask(String last4) {
        return last4 == null ? null : "******" + last4;
    }

    private static byte[] derive(byte[] master, String purpose) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(master);
            sha.update(purpose.getBytes(StandardCharsets.UTF_8));
            return sha.digest();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
