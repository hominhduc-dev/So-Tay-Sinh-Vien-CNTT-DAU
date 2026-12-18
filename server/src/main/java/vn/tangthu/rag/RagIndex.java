package vn.tangthu.rag;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.rag.RagTypes.Match;
import vn.tangthu.rag.RagTypes.Passage;

@Repository
class RagIndex {
    private final JdbcTemplate jdbc;

    RagIndex(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void replace(UUID id, String model, List<Passage> passages, List<float[]> vectors) {
        var document = jdbc.queryForList("SELECT id FROM documents WHERE id = ? FOR UPDATE", UUID.class, id);
        if (document.isEmpty()) throw ApiException.notFound("DOCUMENT_NOT_FOUND", "Tài liệu không còn.");
        jdbc.update("DELETE FROM rag_chunks WHERE document_id = ?", id);
        jdbc.batchUpdate("""
            INSERT INTO rag_chunks (document_id, chunk_no, page_no, body, model_key, embedding)
            VALUES (?, ?, ?, ?, ?, CAST(? AS vector))
            """, java.util.stream.IntStream.range(0, passages.size()).mapToObj(i ->
                new Object[]{id, i, passages.get(i).page(), passages.get(i).text(), model, vector(vectors.get(i))})
                .toList());
    }

    boolean hasCorpus(String model) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM rag_chunks WHERE model_key = ?)", Boolean.class, model));
    }

    List<Match> nearest(String model, float[] query, double maxDistance) {
        return jdbc.query("""
            SELECT d.id, d.title, c.page_no, c.body
            FROM rag_chunks c JOIN documents d ON d.id = c.document_id
            CROSS JOIN (SELECT CAST(? AS vector) q) v
            WHERE c.model_key = ?
              AND CASE WHEN vector_dims(c.embedding) = vector_dims(v.q)
                  THEN (c.embedding <=> v.q) <= ? ELSE FALSE END
            ORDER BY c.embedding <=> v.q, c.document_id, c.chunk_no
            LIMIT 6
            """, (rs, i) -> new Match(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3), rs.getString(4)),
                vector(query), model, maxDistance);
    }

    private static String vector(float[] v) { return Arrays.toString(v); }
}
