package backend.academy.linktracker.scrapper.configuration;

import io.lettuce.core.protocol.ProtocolVersion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.cache.type", havingValue = "VALKEY")
public class LettuceResp3Config {

    @Bean
    public LettuceClientOptionsBuilderCustomizer resp3Customizer() {
        return builder -> builder.protocolVersion(ProtocolVersion.RESP3);
    }
}
