package com.studyai.backend.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * OpenAI 형식 임베딩 API(POST {base-url}/embeddings)를 직접 호출한다.
 * Gemini 호환 엔드포인트는 응답에 usage가 없어서 Spring AI 2.1의 OpenAiEmbeddingModel이 실패하기 때문에 대신 쓴다.
 * (spring.ai.model.embedding=none 으로 자동 구성은 꺼 둠)
 */
@Component
public class OpenAiCompatibleEmbeddingModel implements EmbeddingModel {

    private final RestClient restClient;
    private final String model;
    private final int dimensions;

    public OpenAiCompatibleEmbeddingModel(@Value("${spring.ai.openai.base-url}") String baseUrl,
                                          @Value("${spring.ai.openai.api-key}") String apiKey,
                                          @Value("${app.ai.embedding.model}") String model,
                                          @Value("${app.ai.embedding.dimensions}") int dimensions) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        this.model = model;
        this.dimensions = dimensions;
    }

    record EmbeddingApiRequest(String model, List<String> input, int dimensions, String encoding_format) {
    }

    record EmbeddingApiResponse(List<Item> data) {
        // Gemini는 index를 주지 않는다 → 없으면 받은 순서를 쓴다
        record Item(Integer index, float[] embedding) {
        }
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        EmbeddingApiResponse body = restClient.post()
                .uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmbeddingApiRequest(model, request.getInstructions(), dimensions, "float"))
                .retrieve()
                .body(EmbeddingApiResponse.class);
        if (body == null || body.data() == null) {
            throw new IllegalStateException("임베딩 응답이 비어 있어요");
        }
        List<EmbeddingApiResponse.Item> items = body.data();
        if (items.size() != request.getInstructions().size()) {
            throw new IllegalStateException("임베딩 개수가 맞지 않아요: 요청 " + request.getInstructions().size()
                    + "개, 응답 " + items.size() + "개");
        }
        float[][] ordered = new float[items.size()][];
        for (int i = 0; i < items.size(); i++) {
            EmbeddingApiResponse.Item item = items.get(i);
            ordered[item.index() != null ? item.index() : i] = item.embedding();
        }
        List<Embedding> embeddings = new ArrayList<>();
        for (int i = 0; i < ordered.length; i++) {
            embeddings.add(new Embedding(ordered[i], i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }
}
