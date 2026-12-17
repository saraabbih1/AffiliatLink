package ma.youcode.affiliatlink.affiliate.security;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Base64;

class IpHasherTest {
    private String key(byte value) {
        byte[] b = new byte[32];
        java.util.Arrays.fill(b, value);
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void usesKeyedStableHashWithoutRetainingPlainIp() {
        IpHasher a = new IpHasher(key((byte) 1)), b = new IpHasher(key((byte) 2));
        assertThat(a.hash("192.0.2.1")).matches("[0-9a-f]{64}").isEqualTo(a.hash("192.0.2.1"));
        assertThat(a.hash("192.0.2.1"))
                .isNotEqualTo(a.hash("192.0.2.2"))
                .isNotEqualTo(b.hash("192.0.2.1"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "%%%", "YWJj"})
    void rejectsUnconfiguredOrWeakSecrets(String secret) {
        assertThatIllegalStateException().isThrownBy(() -> new IpHasher(secret));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void rejectsMissingIp(String ip) {
        assertThatIllegalArgumentException().isThrownBy(() -> new IpHasher(key((byte) 1)).hash(ip));
    }
}
