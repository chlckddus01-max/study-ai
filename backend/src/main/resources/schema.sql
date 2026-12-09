-- 서버 시작 때마다 실행 (spring.sql.init). vector 타입이라 JPA 대신 SQL로 관리한다.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS document_chunks (
    id          BIGSERIAL PRIMARY KEY,
    document_id BIGINT      NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    chunk_index INT         NOT NULL,
    page_number INT         NOT NULL,   -- 출처 페이지
    content     TEXT        NOT NULL,
    embedding   vector(768) NOT NULL,
    UNIQUE (document_id, chunk_index)
);

-- 검색은 문서 하나 안에서만 하므로 벡터 인덱스(HNSW) 없이 UNIQUE 인덱스(document_id 선두)로 좁힌 뒤 전부 비교한다.
