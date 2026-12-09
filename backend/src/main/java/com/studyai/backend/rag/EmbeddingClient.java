package com.studyai.backend.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 임베딩 호출에 묶음 전송과 재시도를 더한다.
 * 무료 등급의 요청 제한 때문에 batchSize개씩 묶어 보내고, 429·5xx·네트워크 오류는 지수 백오프로 재시도한다.
 */
@Slf4j
@Component
public class EmbeddingClient {

    /** schema.sql의 vector(768)과 같아야 한다 */
    public static final int DIMENSIONS = 768;
    private static final Duration MAX_WAIT = Duration.ofSeconds(60);
    private static final Duration QUERY_RETRY_WAIT = Duration.ofSeconds(2);

    private final EmbeddingModel embeddingModel;
    private final int batchSize;
    private final int maxRetries;
    private final Duration initialWait;
    private final Sleeper sleeper;

    /** 테스트에서 대기 시간을 건너뛰기 위한 훅 */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    @Autowired
    public EmbeddingClient(EmbeddingModel embeddingModel,
                           @Value("${app.rag.embedding-batch-size}") int batchSize,
                           @Value("${app.rag.embedding-max-retries}") int maxRetries,
                           @Value("${app.rag.embedding-retry-initial-wait}") Duration initialWait) {
        this(embeddingModel, batchSize, maxRetries, initialWait, d -> Thread.sleep(d.toMillis()));
    }

    EmbeddingClient(EmbeddingModel embeddingModel, int batchSize, int maxRetries, Duration initialWait,
                    Sleeper sleeper) {
        this.embeddingModel = embeddingModel;
        this.batchSize = batchSize;
        this.maxRetries = maxRetries;
        this.initialWait = initialWait;
        this.sleeper = sleeper;
    }

    /** 질문 임베딩. 사용자가 답을 기다리는 중이라 짧게 한 번만 재시도한다 */
    public float[] embedQuery(String text) {
        return embedBatchWithRetry(List.of(text), Math.min(1, maxRetries), QUERY_RETRY_WAIT, QUERY_RETRY_WAIT).getFirst();
    }

    /** 묶음 하나가 끝날 때마다 (완료 수, 전체 수)를 알린다 */
    @FunctionalInterface
    public interface ProgressListener {
        ProgressListener NONE = (done, total) -> {
        };

        void onProgress(int done, int total);
    }

    public List<float[]> embedAll(List<String> texts) {
        return embedAll(texts, ProgressListener.NONE);
    }

    /** 결과 순서는 입력 순서와 같다 */
    public List<float[]> embedAll(List<String> texts, ProgressListener listener) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            List<String> batch = texts.subList(from, Math.min(texts.size(), from + batchSize));
            if (texts.size() > batchSize) {
                log.info("임베딩 {}~{}/{}", from + 1, from + batch.size(), texts.size());
            }
            vectors.addAll(embedBatchWithRetry(batch, maxRetries, initialWait, MAX_WAIT));
            listener.onProgress(vectors.size(), texts.size());
        }
        return vectors;
    }

    private List<float[]> embedBatchWithRetry(List<String> batch, int maxRetries, Duration initialWait,
                                              Duration maxWait) {
        Duration wait = initialWait;
        for (int attempt = 0; ; attempt++) {
            try {
                return fitDimensions(embeddingModel.embed(batch), batch.size());
            } catch (RuntimeException e) {
                if (!isRetryable(e) || attempt >= maxRetries) {
                    throw e;
                }
                Duration delay = min(retryAfter(e).orElse(wait), maxWait);
                log.warn("임베딩 요청 제한/일시 오류 → {}초 후 재시도 ({}/{}): {}",
                        delay.toSeconds(), attempt + 1, maxRetries, e.getMessage());
                sleep(delay);
                wait = min(wait.multipliedBy(2), maxWait);
            }
        }
    }

    /**
     * dimensions 옵션이 무시돼 더 긴 벡터가 오면 앞 768개만 쓰고 다시 정규화한다.
     * gemini-embedding-001은 MRL 방식이라 앞부분만 잘라도 의미가 유지된다.
     */
    static List<float[]> fitDimensions(List<float[]> result, int expectedCount) {
        if (result == null || result.size() != expectedCount) {
            throw new IllegalStateException("임베딩 개수가 맞지 않아요: 요청 " + expectedCount + "개, 응답 "
                    + (result == null ? 0 : result.size()) + "개");
        }
        List<float[]> fitted = new ArrayList<>(result.size());
        for (float[] v : result) {
            if (v.length == DIMENSIONS) {
                fitted.add(v);
            } else if (v.length > DIMENSIONS) {
                fitted.add(truncateAndNormalize(v));
            } else {
                throw new IllegalStateException("임베딩 차원이 " + v.length + "이에요. " + DIMENSIONS
                        + " 이상이어야 해요 (app.ai.embedding 설정 확인)");
            }
        }
        return fitted;
    }

    private static float[] truncateAndNormalize(float[] v) {
        float[] out = Arrays.copyOf(v, DIMENSIONS);
        double norm = 0;
        for (float x : out) norm += x * x;
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] / norm);
        }
        return out;
    }

    /** 429, 5xx, 네트워크 오류만 재시도한다 */
    static boolean isRetryable(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof RestClientResponseException re) {
                int status = re.getStatusCode().value();
                return status == 429 || status >= 500;
            }
            if (t instanceof ResourceAccessException) {
                return true;
            }
        }
        return false;
    }

    /** Retry-After 헤더(초) */
    private static Optional<Duration> retryAfter(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof RestClientResponseException re && re.getResponseHeaders() != null) {
                try {
                    return Optional.ofNullable(re.getResponseHeaders().getFirst("Retry-After"))
                            .map(v -> Duration.ofSeconds(Long.parseLong(v.trim())))
                            .map(d -> min(d, MAX_WAIT));
                } catch (RuntimeException ignored) {
                    return Optional.empty(); // 날짜 형식이면 기본 대기 시간 사용
                }
            }
        }
        return Optional.empty();
    }

    private void sleep(Duration delay) {
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("임베딩 재시도 대기 중 중단됨", ie);
        }
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
