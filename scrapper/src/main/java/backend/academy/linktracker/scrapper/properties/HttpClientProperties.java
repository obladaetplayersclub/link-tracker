package backend.academy.linktracker.scrapper.properties;

import java.time.Duration;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.http-client")
@Getter
@Setter
@NoArgsConstructor
public class HttpClientProperties {

    private Timeouts github = new Timeouts();
    private Timeouts stackoverflow = new Timeouts();
    private Timeouts bot = new Timeouts();

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Timeouts {
        private Duration connectTimeout = Duration.ofSeconds(2);
        private Duration readTimeout = Duration.ofSeconds(5);
    }
}
