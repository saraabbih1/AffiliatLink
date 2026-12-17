package ma.youcode.affiliatlink.affiliate;

import ma.youcode.affiliatlink.affiliate.entity.*;

import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public final class TestFixtures {
    public static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final String HASH = "a".repeat(64);

    private TestFixtures() {}

    public static Participation participation() {
        Participation p = new Participation(7L, 4L);
        ReflectionTestUtils.setField(p, "id", 1L);
        return p;
    }

    public static Click click(boolean billable) {
        return click(billable, NOW);
    }

    public static Click click(boolean billable, Instant at) {
        Click c = new Click(participation(), HASH, billable, at);
        ReflectionTestUtils.setField(c, "id", UUID.randomUUID());
        return c;
    }

    public static Conversion conversion() {
        Conversion c = new Conversion(click(true), 15L, "CMD-1001", ConversionType.SALE, NOW);
        ReflectionTestUtils.setField(c, "id", 1L);
        return c;
    }

    public static Commission commission() {
        Commission c = Commission.forClick(click(true), new BigDecimal("50.00"), NOW);
        ReflectionTestUtils.setField(c, "id", 1L);
        return c;
    }

    public static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        public MutableClock() {
            now = new AtomicReference<>(NOW);
        }

        public void advance(Duration duration) {
            now.updateAndGet(i -> i.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }
}
