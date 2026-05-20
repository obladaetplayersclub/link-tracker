package backend.academy.linktracker.scrapper.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(value = "app.cache")
public class CacheProperties {
    private CacheType cacheType = CacheType.NONE;
    private Duration listLinksTtl = Duration.ofMinutes(5);

    public CacheType getType() {
        return cacheType;
    }

    public void setType(CacheType type) {
        this.cacheType = type;
    }

    public Duration getListLinksTtl() {
        return listLinksTtl;
    }

    public void setListLinksTtl(Duration listLinksTtl) {
        this.listLinksTtl = listLinksTtl;
    }

    public enum CacheType {
        NONE,
        VALKEY
    }
}
