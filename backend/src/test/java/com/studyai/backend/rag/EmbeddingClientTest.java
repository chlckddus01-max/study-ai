package com.studyai.backend.rag;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.ai.embedding.EmbeddingModel;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmbeddingClientTest {

    private final EmbeddingModel model = mock(EmbeddingModel.class);
    private final List<Duration> sleeps = new ArrayList<>(); // 실제로 기다리지 않고 "기다린 시간"만 기록
    private final EmbeddingClient client =
            new EmbeddingClient(model, 20, 5, Duration.ofSeconds(5), sleeps::add);

    @Test
    void sendsTextsInBatchesAndKeepsOrder() {
        FakeEmbeddings.stub(model);
        List<String> texts = IntStream.range(0, 45).mapToObj(i -> "text " + i).toList();

        List<float[]> vectors = client.embedAll(texts);

        assertThat(vectors).hasSize(45);
        assertThat(vectors.get(44)).isEqualTo(FakeEmbeddings.vectorOf("text 44"));
        verify(model, times(3)).embed(anyList()); // 20 + 20 + 5 → 요청 3번
    }

    @Test
    void waitsAndRetriesWhenRateLimited() {
        RestClientResponseException rateLimited = serviceError(429);
        when(model.embed(anyList()))
                .thenThrow(rateLimited)
                .thenThrow(rateLimited)
                .thenReturn(List.of(new float[768]));

        assertThat(client.embedAll(List.of("a"))).hasSize(1);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(10)); // 기다리는 시간이 2배씩
    }

    @Test
    void givesUpAfterMaxRetries() {
        RestClientResponseException error = serviceError(503);
        when(model.embed(anyList())).thenThrow(error);

        assertThatThrownBy(() -> client.embedAll(List.of("a"))).isInstanceOf(RestClientResponseException.class);
        assertThat(sleeps).hasSize(5);
        assertThat(sleeps.getLast()).isEqualTo(Duration.ofSeconds(60)); // 최대 60초
    }

    @Test
    void doesNotRetryClientErrors() {
        RestClientResponseException error = serviceError(400);
        when(model.embed(anyList())).thenThrow(error);

        assertThatThrownBy(() -> client.embedAll(List.of("a"))).isInstanceOf(RestClientResponseException.class);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void queryRetriesOnlyOnceBriefly() {
        RestClientResponseException error = serviceError(429);
        when(model.embed(anyList())).thenThrow(error);

        assertThatThrownBy(() -> client.embedQuery("질문")).isInstanceOf(RestClientResponseException.class);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
    }

    @Test
    void longerVectorsAreTruncatedTo768AndNormalized() {
        float[] full = new float[3072];
        full[0] = 3;
        full[1] = 4;
        full[1000] = 100; // 768 뒤쪽 값은 버려진다
        when(model.embed(anyList())).thenReturn(List.of(full));

        float[] v = client.embedAll(List.of("a")).getFirst();

        assertThat(v).hasSize(768);
        assertThat(v[0]).isCloseTo(0.6f, within(1e-6f)); // (3,4) → 길이 1로: (0.6, 0.8)
        assertThat(v[1]).isCloseTo(0.8f, within(1e-6f));
    }

    @Test
    void rejectsShorterVectors() {
        when(model.embed(anyList())).thenReturn(List.of(new float[512]));

        assertThatThrownBy(() -> client.embedAll(List.of("a")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("512");
    }

    private static RestClientResponseException serviceError(int status) {
        return status >= 500
                ? HttpServerErrorException.create(HttpStatusCode.valueOf(status), "error", new HttpHeaders(), null, null)
                : HttpClientErrorException.create(HttpStatusCode.valueOf(status), "error", new HttpHeaders(), null, null);
    }

    @Test
    void honorsRetryAfterHeader() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Retry-After", "7");
        RestClientResponseException error =
                HttpClientErrorException.create(HttpStatusCode.valueOf(429), "error", headers, null, null);
        when(model.embed(anyList())).thenThrow(error).thenReturn(List.of(new float[768]));

        client.embedAll(List.of("a"));
        assertThat(sleeps).containsExactly(Duration.ofSeconds(7));
    }
}
