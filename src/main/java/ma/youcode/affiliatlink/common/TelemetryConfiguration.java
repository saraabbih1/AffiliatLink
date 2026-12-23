package ma.youcode.affiliatlink.common;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;

@Configuration(proxyBeanMethods = false)
public class TelemetryConfiguration {
    @Bean org.springframework.beans.factory.InitializingBean installTelemetryAppender(ObjectProvider<OpenTelemetry> telemetry) {
        return () -> telemetry.ifAvailable(OpenTelemetryAppender::install);
    }

    @Bean ContextPropagatingTaskDecorator telemetryTaskDecorator() {
        return new ContextPropagatingTaskDecorator();
    }
}

