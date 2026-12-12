package com.paysplit.destination;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paysplit.config.SecurityProperties;
import com.paysplit.destination.service.AccountCrypto;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AccountCryptoTest {
    private static AccountCrypto crypto(byte fill) {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, fill);
        return new AccountCrypto(new SecurityProperties(null, null, null, Base64.getEncoder().encodeToString(key),
                null, 0, 0));
    }

    @Test
    void roundTripAndRandomIv() {
        AccountCrypto c = crypto((byte) 1);
        String a = c.encrypt("0123456789");
        String b = c.encrypt("0123456789");
        assertNotEquals(a, b, "same plaintext must not give the same ciphertext");
        assertEquals("0123456789", c.decrypt(a));
        assertEquals(false, a.contains("0123456789"));
    }

    @Test
    void wrongKeyOrTamperingIsDetected() {
        String ct = crypto((byte) 1).encrypt("0123456789");
        assertThrows(IllegalStateException.class, () -> crypto((byte) 2).decrypt(ct));
        byte[] raw = Base64.getDecoder().decode(ct);
        raw[raw.length - 1] ^= 1;
        assertThrows(IllegalStateException.class, () -> crypto((byte) 1).decrypt(Base64.getEncoder().encodeToString(raw)));
    }

    @Test
    void blindIndexIsStableAndKeyed() {
        assertEquals(crypto((byte) 1).blindIndex("058", "0123456789"), crypto((byte) 1).blindIndex("058", "0123456789"));
        assertNotEquals(crypto((byte) 1).blindIndex("058", "0123456789"), crypto((byte) 2).blindIndex("058", "0123456789"));
        assertNotEquals(crypto((byte) 1).blindIndex("058", "0123456789"), crypto((byte) 1).blindIndex("044", "0123456789"));
    }

    @Test
    void maskShowsLastFourOnly() {
        assertEquals("******6789", AccountCrypto.mask("6789"));
    }

    @Test
    void refusesMissingOrShortKey() {
        assertThrows(IllegalStateException.class, () -> new AccountCrypto(new SecurityProperties(null, null, null, "", null, 0, 0)));
        assertThrows(IllegalStateException.class, () -> new AccountCrypto(new SecurityProperties(null, null, null,
                Base64.getEncoder().encodeToString(new byte[16]), null, 0, 0)));
    }
}
