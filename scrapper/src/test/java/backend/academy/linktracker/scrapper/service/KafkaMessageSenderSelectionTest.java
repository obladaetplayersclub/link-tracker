package backend.academy.linktracker.scrapper.service;

import static org.assertj.core.api.Assertions.assertThat;

import backend.academy.linktracker.scrapper.kafka.KafkaContainersConfiguration;
import backend.academy.linktracker.scrapper.service.resilience.ResilientMessageSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
        properties = {"app.kafka.topic=link-updates-test", "app.kafka.partitions=1", "app.kafka.replication-factor=1"})
class KafkaMessageSenderSelectionTest extends KafkaContainersConfiguration {

    @Autowired
    private ApplicationContext context;

    @Test
    void kafkaMessageSender_isAvailableAsFallback() {
        KafkaMessageSender kafkaSender = context.getBean(KafkaMessageSender.class);
        assertThat(kafkaSender).isNotNull();
    }

    @Test
    void resilientMessageSender_isPrimary() {
        MessageSender primary = context.getBean(MessageSender.class);
        assertThat(primary).isInstanceOf(ResilientMessageSender.class);
    }
}
