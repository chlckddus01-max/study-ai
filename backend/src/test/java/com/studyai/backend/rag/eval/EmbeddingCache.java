package com.studyai.backend.rag.eval;

import com.studyai.backend.rag.EmbeddingClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 평가용 임베딩 캐시. 같은 글(조각·질문)은 한 번만 API로 보내고 결과를 파일에 저장해 둔다.
 * 청킹 설정을 바꿔 여러 번 돌려도 바뀐 조각만 새로 임베딩하므로 무료 등급 요청 수를 아낄 수 있다.
 */
class EmbeddingCache {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final EmbeddingClient client;
    private final Path file;
    private final String modelKey;
    private final Map<String, float[]> vectors;
    private int apiTexts;

    EmbeddingCache(EmbeddingClient client, Path file, String modelKey) {
        this.client = client;
        this.file = file;
        this.modelKey = modelKey;
        this.vectors = Files.exists(file)
                ? new HashMap<>(JSON.readValue(file.toFile(), new TypeReference<Map<String, float[]>>() {
        }))
                : new HashMap<>();
    }

    /** 결과 순서는 입력 순서와 같다 */
    List<float[]> embed(List<String> texts) {
        Map<String, String> missing = new LinkedHashMap<>(); // key → text (같은 글이 여러 번 나와도 한 번만)
        for (String text : texts) {
            String key = key(text);
            if (!vectors.containsKey(key)) missing.put(key, text);
        }
        if (!missing.isEmpty()) {
            List<String> keys = new ArrayList<>(missing.keySet());
            List<float[]> fresh = client.embedAll(new ArrayList<>(missing.values()));
            for (int i = 0; i < keys.size(); i++) vectors.put(keys.get(i), fresh.get(i));
            apiTexts += keys.size();
            save();
        }
        return texts.stream().map(t -> vectors.get(key(t))).toList();
    }

    float[] embed(String text) {
        return embed(List.of(text)).getFirst();
    }

    /** 이번 실행에서 API로 보낸 글 수 */
    int apiTexts() {
        return apiTexts;
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            JSON.writeValue(file.toFile(), vectors);
        } catch (Exception e) {
            throw new IllegalStateException("임베딩 캐시 저장 실패: " + file, e);
        }
    }

    private String key(String text) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest((modelKey + "\n" + text).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
