package backend.academy.linktracker.scrapper.service.resilience;

import backend.academy.linktracker.scrapper.client.GitHubClient;
import backend.academy.linktracker.scrapper.client.dto.GitHub.GitHubRepoResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@SuppressWarnings({"PMD.UnusedPrivateMethod", "PMD.UnusedFormalParameter"})
public class ResilientGitHubClient {

    private final GitHubClient delegate;

    @CircuitBreaker(name = "github")
    @Retry(name = "github", fallbackMethod = "getRepositoryFallback")
    public GitHubRepoResponse getRepository(String owner, String repo) {
        return delegate.getRepository(owner, repo);
    }

    @CircuitBreaker(name = "github")
    @Retry(name = "github", fallbackMethod = "getIssuesFallback")
    public List<GitHubRepoResponse.GitHubIssueResponse> getIssues(String owner, String repo, String since) {
        return delegate.getIssues(owner, repo, since);
    }

    private GitHubRepoResponse getRepositoryFallback(String owner, String repo, Throwable t) {
        log.atWarn()
                .addKeyValue("owner", owner)
                .addKeyValue("repo", repo)
                .addKeyValue("exception_class", t.getClass().getName())
                .setCause(t)
                .log("GitHub unavailable, returning null repo");
        return null;
    }

    private List<GitHubRepoResponse.GitHubIssueResponse> getIssuesFallback(
            String owner, String repo, String since, Throwable t) {
        log.atWarn()
                .addKeyValue("owner", owner)
                .addKeyValue("repo", repo)
                .setCause(t)
                .log("GitHub unavailable, returning empty issues list");
        return List.of();
    }
}
