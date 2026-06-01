package backend.academy.linktracker.scrapper.service.resilience;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.service.HttpMessageSender;
import backend.academy.linktracker.scrapper.service.KafkaMessageSender;
import backend.academy.linktracker.scrapper.service.MessageSender;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Primary
@RequiredArgsConstructor
@SuppressWarnings({"PMD.UnusedPrivateMethod", "PMD.UnusedFormalParameter"})
public class ResilientMessageSender implements MessageSender {

    private final HttpMessageSender httpSender;
    private final KafkaMessageSender kafkaSender;

    @Override
    @CircuitBreaker(name = "bot")
    @Retry(name = "bot", fallbackMethod = "sendViaKafka")
    public void send(LinkUpdate linkUpdate) {
        httpSender.send(linkUpdate);
    }

    private void sendViaKafka(LinkUpdate linkUpdate, Throwable t) {
        log.atWarn()
                .addKeyValue("link_id", linkUpdate.id())
                .setCause(t)
                .log("HTTP bot transport failed, falling back to Kafka");
        kafkaSender.send(linkUpdate);
    }
}
