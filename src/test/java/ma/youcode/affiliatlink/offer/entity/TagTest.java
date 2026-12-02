package ma.youcode.affiliatlink.offer.entity;

import ma.youcode.affiliatlink.common.InvalidRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class TagTest {
    @ParameterizedTest
    @ValueSource(strings = {" JAVA ", "Java", "java"})
    void shouldNormalizeName(String name) {
        assertThat(new Tag(name).getName()).isEqualTo("java");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void shouldRejectBlankName(String name) {
        assertThatThrownBy(() -> new Tag(name)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void shouldEnforceNameLengthBoundary() {
        assertThat(new Tag("a".repeat(50)).getName()).hasSize(50);
        assertThatThrownBy(() -> new Tag("a".repeat(51))).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void shouldRejectNullName() {
        assertThatNullPointerException().isThrownBy(() -> new Tag(null)).withMessage("Tag name cannot be null");
    }
}
