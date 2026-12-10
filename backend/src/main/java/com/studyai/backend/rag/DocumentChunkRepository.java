package com.studyai.backend.rag;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * document_chunks 테이블. vector 타입과 pgvector 연산자(<=>, 코사인 거리)를 쓰기 위해 JdbcTemplate으로 다룬다.
 * 벡터는 "[0.1,0.2,...]" 문자열로 보내고 SQL에서 CAST(? AS vector)로 바꾼다.
 */
@Repository
@RequiredArgsConstructor
public class DocumentChunkRepository {

    private static final int INSERT_BATCH = 100;

    private final JdbcTemplate jdbc;

    public record NewChunk(int pageNumber, String content, float[] embedding) {
    }

    /** similarity = 1 - 코사인 거리 */
    public record ScoredChunk(int pageNumber, String content, double similarity) {
    }

    /**
     * 문서의 조각을 통째로 교체한다. 실패하면 기존 조각이 그대로 남는다.
     * 트랜잭션을 짧게 유지하려고 임베딩은 호출 전에 끝내 둔다.
     */
    @Transactional
    public void replaceAll(long documentId, List<NewChunk> chunks) {
        jdbc.update("DELETE FROM document_chunks WHERE document_id = ?", documentId);
        String sql = """
                INSERT INTO document_chunks (document_id, chunk_index, page_number, content, embedding)
                VALUES (?, ?, ?, ?, CAST(? AS vector))
                """;
        // 파라미터 문자열이 한꺼번에 메모리에 올라가지 않도록 나눠 보낸다
        for (int from = 0; from < chunks.size(); from += INSERT_BATCH) {
            List<Object[]> rows = new ArrayList<>();
            for (int i = from; i < Math.min(chunks.size(), from + INSERT_BATCH); i++) {
                NewChunk c = chunks.get(i);
                rows.add(new Object[]{documentId, i, c.pageNumber(), c.content(), toVectorLiteral(c.embedding())});
            }
            jdbc.batchUpdate(sql, rows);
        }
    }

    /**
     * 한 문서 안에서 가장 비슷한 조각 topK개.
     * 문서 하나의 조각은 수백 개 수준이라 벡터 인덱스 없이 전부 비교한다(정확한 검색).
     */
    public List<ScoredChunk> findMostSimilar(long documentId, float[] queryEmbedding, int topK) {
        String sql = """
                SELECT page_number, content, 1 - (embedding <=> CAST(? AS vector)) AS similarity
                FROM document_chunks
                WHERE document_id = ?
                ORDER BY embedding <=> CAST(? AS vector)
                LIMIT ?
                """;
        String vector = toVectorLiteral(queryEmbedding);
        return jdbc.query(sql,
                (rs, i) -> new ScoredChunk(rs.getInt("page_number"), rs.getString("content"), rs.getDouble("similarity")),
                vector, documentId, vector, topK);
    }

    public int countByDocumentId(long documentId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = ?", Integer.class, documentId);
        return count == null ? 0 : count;
    }

    /** 조각 원문과 페이지 (퀴즈 재료용) */
    public record PageText(int pageNumber, String content) {
    }

    /** 글자 수가 minChars 이상인 조각의 번호(chunk_index)만, 순서대로. 숫자만 읽으므로 조각이 많아도 가볍다 */
    public List<Integer> findChunkIndexes(long documentId, int minChars) {
        return jdbc.queryForList("""
                SELECT chunk_index FROM document_chunks
                WHERE document_id = ? AND char_length(content) >= ?
                ORDER BY chunk_index
                """, Integer.class, documentId, minChars);
    }

    /** 고른 번호의 조각만 원문까지 읽는다 */
    public List<PageText> findByChunkIndexes(long documentId, List<Integer> chunkIndexes) {
        if (chunkIndexes.isEmpty()) return List.of();
        return jdbc.query("""
                        SELECT page_number, content FROM document_chunks
                        WHERE document_id = ? AND chunk_index = ANY (?)
                        ORDER BY chunk_index
                        """,
                (rs, i) -> new PageText(rs.getInt("page_number"), rs.getString("content")),
                documentId, chunkIndexes.toArray(Integer[]::new));
    }

    /** 페이지 텍스트는 있는데 조각이 없는 문서 (RAG 도입 전에 올라온 문서) */
    public List<Long> findDocumentIdsWithPagesButNoChunks() {
        return jdbc.queryForList("""
                SELECT d.id FROM documents d
                WHERE EXISTS (SELECT 1 FROM document_pages p WHERE p.document_id = d.id)
                  AND NOT EXISTS (SELECT 1 FROM document_chunks c WHERE c.document_id = d.id)
                ORDER BY d.id
                """, Long.class);
    }

    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 12).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
