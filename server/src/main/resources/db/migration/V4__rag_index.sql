CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE rag_chunks (
    document_id UUID NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    chunk_no INTEGER NOT NULL CHECK (chunk_no >= 0),
    page_no INTEGER NOT NULL CHECK (page_no > 0),
    body TEXT NOT NULL CHECK (length(body) > 0),
    model_key TEXT NOT NULL,
    embedding vector NOT NULL,
    PRIMARY KEY (document_id, chunk_no)
);
CREATE INDEX rag_chunks_model_idx ON rag_chunks (model_key);
