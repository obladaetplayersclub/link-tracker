package backend.academy.linktracker.scrapper.service;

import static org.assertj.core.api.Assertions.assertThat;

import backend.academy.linktracker.scrapper.kafka.KafkaContainersConfiguration;
import backend.academy.linktracker.scrapper.service.resilience.ResilientMessageSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class HttpMessageSenderSelectionTest extends KafkaContainersConfiguration {

    @Autowired
    private ApplicationContext context;

    @Test
    void primaryMessageSender_isResilientMessageSender() {
        MessageSender sender = context.getBean(MessageSender.class);
        assertThat(sender).isInstanceOf(ResilientMessageSender.class);
    }

    @Test
    void httpMessageSender_isStillAvailableAsDelegate() {
        HttpMessageSender httpSender = context.getBean(HttpMessageSender.class);
        assertThat(httpSender).isNotNull();
    }
}
