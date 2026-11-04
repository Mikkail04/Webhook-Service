package webhook_service.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import org.junit.jupiter.api.Test;

class HmacSignerTest {

    private final HmacSigner signer = new HmacSigner();

    @Test
    void matchesPublishedTestVector() {
        String signature = signer.sign("key", "The quick brown fox jumps over the lazy dog");
        assertEquals("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8", signature);
    }

    @Test
    void differentBodyGivesDifferentSignature() {
        String original = signer.sign("key", "The quick brown fox jumps over the lazy dog");
        String tampered = signer.sign("key", "The quick brown fox jumps over the lazy dot");
        assertNotEquals(original, tampered);
    }

    @Test 
    void differentSecretsGivesDifferentSignature() {
        String string1 = signer.sign("key", "The quick brown fox jumps over the lazy dog");
        String string2 = signer.sign("key2", "The quick brown fox jumps over the lazy dog");
        assertNotEquals(string1, string2);
    }
}
