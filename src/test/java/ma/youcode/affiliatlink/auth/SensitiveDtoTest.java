package ma.youcode.affiliatlink.auth;

import java.util.UUID;
import ma.youcode.affiliatlink.auth.dto.LoginRequest;
import ma.youcode.affiliatlink.auth.dto.LoginResponse;
import ma.youcode.affiliatlink.auth.dto.RefreshRequest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDtoTest {
    @Test
    void diagnosticsDoNotExposeCredentialsOrTokens() {
        String sensitive = UUID.randomUUID().toString();
        assertThat(new LoginRequest(sensitive, sensitive).toString().contains(sensitive)).isFalse();
        assertThat(new LoginResponse(sensitive, sensitive).toString().contains(sensitive)).isFalse();
        assertThat(new RefreshRequest(sensitive).toString().contains(sensitive)).isFalse();
    }
}
