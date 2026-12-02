package ma.youcode.affiliatlink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import ma.youcode.affiliatlink.config.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AffiliatLinkApplicationIT {

    @Test
    void contextLoads() {
    }

}
