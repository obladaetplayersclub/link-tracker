package backend.academy.linktracker.scrapper.service.resilience;

import backend.academy.linktracker.scrapper.client.StackOverflowClient;
import backend.academy.linktracker.scrapper.client.dto.StackOverflow.StackOverflowAnswerResponse;
import backend.academy.linktracker.scrapper.client.dto.StackOverflow.StackOverflowQuestionResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@SuppressWarnings({"PMD.UnusedPrivateMethod", "PMD.UnusedFormalParameter"})
public class ResilientStackOverflowClient {
    private final StackOverflowClient delegate;

    @CircuitBreaker(name = "stackoverflow")
    @Retry(name = "stackoverflow", fallbackMethod = "getQuestionFallback")
    public StackOverflowQuestionResponse getQuestion(long id, String site, String key, String accessToken) {
        return delegate.getQuestion(id, site, key, accessToken);
    }

    @CircuitBreaker(name = "stackoverflow")
    @Retry(name = "stackoverflow", fallbackMethod = "getCommentsFallback")
    public StackOverflowAnswerResponse getComments(
            long id, String site, String key, String accessToken, long fromdate) {
        return delegate.getComments(id, site, key, accessToken, fromdate);
    }

    @CircuitBreaker(name = "stackoverflow")
    @Retry(name = "stackoverflow", fallbackMethod = "getAnswersFallback")
    public StackOverflowAnswerResponse getAnswers(long id, String site, String key, String accessToken, long fromdate) {
        return delegate.getAnswers(id, site, key, accessToken, fromdate);
    }

    private StackOverflowQuestionResponse getQuestionFallback(
            long id, String site, String key, String accessToken, Throwable t) {
        log.atWarn()
                .addKeyValue("id", id)
                .addKeyValue("site", site)
                .addKeyValue("key", key)
                .setCause(t)
                .log("Smth went wrong");
        return null;
    }

    private StackOverflowAnswerResponse getCommentsFallback(
            long id, String site, String key, String accessToken, long fromdate, Throwable t) {
        log.atWarn()
                .addKeyValue("id", id)
                .addKeyValue("site", site)
                .addKeyValue("key", key)
                .addKeyValue("fromdate", fromdate)
                .setCause(t)
                .log("Smth went wrong");
        return null;
    }

    private StackOverflowAnswerResponse getAnswersFallback(
            long id, String site, String key, String accessToken, long fromdate, Throwable t) {
        log.atWarn()
                .addKeyValue("id", id)
                .addKeyValue("site", site)
                .addKeyValue("key", key)
                .addKeyValue("fromdate", fromdate)
                .setCause(t)
                .log("Smth went wrong");
        return null;
    }
}
