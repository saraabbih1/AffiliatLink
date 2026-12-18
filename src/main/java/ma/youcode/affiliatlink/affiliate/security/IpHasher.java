package ma.youcode.affiliatlink.affiliate.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Component
public class IpHasher {

    private final SecretKeySpec key;

    public IpHasher(@Value("${affiliatlink.affiliate.ip-hash-secret-base64}") String secretBase64) {
        if (secretBase64 == null || secretBase64.isBlank()) {
            throw new IllegalStateException("AFFILIATE_IP_HASH_SECRET_BASE64 must be configured");
        }

        final byte[] secretBytes;

        try {
            secretBytes = Base64.getDecoder().decode(secretBase64);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Affiliate IP hash secret must contain valid Base64");
        }

        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "Affiliate IP hash secret must contain at least 32 bytes");
        }

        this.key = new SecretKeySpec(secretBytes, "HmacSHA256");
    }

    public String hash(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            throw new IllegalArgumentException("IP address is required");
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);

            byte[] result = mac.doFinal(ipAddress.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(result);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Cannot hash IP address", exception);
        }
    }
}
