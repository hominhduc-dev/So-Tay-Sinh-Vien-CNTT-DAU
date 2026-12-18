package vn.tangthu.rag;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.rag.RagGapRules.Topic;

/** Aggregate only. Free-text and user IDs are not persisted in the knowledge-gap tables. */
@Service
class RagGapService {
    static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int RETENTION_DAYS = 90;
    private static final int GROUP_ACTIVE_DAYS = 35;
    private static final int ROW_LIMIT = 60;
    private final JdbcTemplate jdbc;
    private final byte[] key;
    private final double groupingDistance;

    RagGapService(JdbcTemplate jdbc, @Value("${app.jwt.secret}") String secret,
                  @Value("${rag.gaps.distance:0.20}") double groupingDistance) {
        if (!Double.isFinite(groupingDistance) || groupingDistance <= 0 || groupingDistance > 1)
            throw new IllegalArgumentException("rag.gaps.distance phải > 0 và <= 1.");
        this.jdbc = jdbc;
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        this.groupingDistance = groupingDistance;
    }

    public record Settings(LocalDate from, LocalDate until, int alertStudents) {}
    public record Gap(UUID id, String topic, long students, long attempts, boolean graduation) {}
    public record Report(LocalDate weekFrom, LocalDate weekUntil, Settings settings, boolean seasonActive,
                         List<Gap> early, List<Gap> weekly) {}

    @Transactional
    public void record(UUID studentId, String question, String modelKey, float[] vector) {
        String normalized = RagGapRules.exactKeyText(question);
        if (normalized.isBlank()) return;
        LocalDate today = LocalDate.now(REPORT_ZONE);
        Topic topic = RagGapRules.topic(question);
        // Lock matching + group creation, so concurrent identical/near requests don't create two groups.
        jdbc.query("SELECT pg_advisory_xact_lock(1661915527)", (RowCallbackHandler) rs -> {});
        String alias = hash("question:v1:" + normalized);
        UUID group = jdbc.query("""
                SELECT a.group_id FROM rag_gap_aliases a JOIN rag_gap_groups g ON g.id=a.group_id
                WHERE a.question_key=? AND g.last_seen>=?
                """, (rs, n) -> rs.getObject(1, UUID.class), alias, today.minusDays(GROUP_ACTIVE_DAYS))
                .stream().findFirst().orElse(null);
        String v = vector == null ? null : Arrays.toString(vector);
        if (group == null && v != null) {
            group = jdbc.query("""
                SELECT g.id FROM rag_gap_groups g
                CROSS JOIN (SELECT CAST(? AS vector) q) v
                WHERE g.topic_key=? AND g.model_key=? AND g.last_seen>=?
                  AND CASE WHEN vector_dims(g.embedding)=vector_dims(v.q)
                        THEN (g.embedding <=> v.q) <= ? ELSE FALSE END
                ORDER BY g.embedding <=> v.q, g.id LIMIT 1
                """, (rs, n) -> rs.getObject(1, UUID.class), v, topic.name(), modelKey,
                    today.minusDays(GROUP_ACTIVE_DAYS), groupingDistance).stream().findFirst().orElse(null);
        }
        if (group == null) {
            group = UUID.randomUUID();
            jdbc.update("""
                INSERT INTO rag_gap_groups(id,topic_key,model_key,embedding,last_seen)
                VALUES(?,?,?,CAST(? AS vector),?)
                """, group, topic.name(), modelKey, v, today);
        } else {
            jdbc.update("""
                UPDATE rag_gap_groups SET last_seen=?,
                  model_key=CASE WHEN embedding IS NULL AND CAST(? AS vector) IS NOT NULL THEN ? ELSE model_key END,
                  embedding=COALESCE(embedding,CAST(? AS vector)) WHERE id=?
                """, today, v, modelKey, v, group);
        }
        jdbc.update("""
            INSERT INTO rag_gap_aliases(question_key,group_id,last_seen) VALUES(?,?,?)
            ON CONFLICT(question_key) DO UPDATE SET group_id=EXCLUDED.group_id,last_seen=EXCLUDED.last_seen
            """, alias, group, today);
        jdbc.update("""
            INSERT INTO rag_gap_hits(group_id,day,student_key,attempts) VALUES(?,?,?,1)
            ON CONFLICT(group_id,day,student_key) DO UPDATE
              SET attempts=LEAST(rag_gap_hits.attempts+1,1000000)
            """, group, today, hash("student:v1:" + group + ":" + studentId));
    }

    @Transactional
    public Report report() {
        LocalDate today = LocalDate.now(REPORT_ZONE);
        LocalDate retention = today.minusDays(RETENTION_DAYS);
        jdbc.update("DELETE FROM rag_gap_hits WHERE day < ?", retention);
        jdbc.update("DELETE FROM rag_gap_aliases WHERE last_seen < ?", retention);
        jdbc.update("DELETE FROM rag_gap_groups WHERE last_seen < ?", retention);
        var settings = settings();
        var week = RagGapRules.weeklyWindow(today);
        boolean active = RagGapRules.active(today, settings.from(), settings.until());
        var early = active ? rows(settings.from(), today.plusDays(1), true, settings.alertStudents()) : List.<Gap>of();
        return new Report(week.from(), week.before().minusDays(1), settings, active,
                early, rows(week.from(), week.before(), false, 1));
    }

    @Transactional(readOnly = true)
    public int earlyCount() {
        LocalDate today = LocalDate.now(REPORT_ZONE);
        var config = settings();
        return RagGapRules.active(today, config.from(), config.until())
                ? rows(config.from(), today.plusDays(1), true, config.alertStudents()).size() : 0;
    }

    @Transactional
    public Settings configure(LocalDate from, LocalDate until, int threshold) {
        if (threshold < 1 || threshold > 100) throw ApiException.validation("Ngưỡng phải từ 1 đến 100 sinh viên.");
        if (from == null ^ until == null) throw ApiException.validation("Nhập cả ngày bắt đầu và kết thúc, hoặc bỏ trống cả hai.");
        if (from != null && (until.isBefore(from) || until.isAfter(from.plusDays(89))))
            throw ApiException.validation("Ngày kết thúc không trước ngày bắt đầu; tối đa 90 ngày.");
        jdbc.update("UPDATE rag_gap_settings SET graduation_from=?,graduation_until=?,alert_students=? WHERE singleton",
                from, until, threshold);
        return new Settings(from, until, threshold);
    }

    private Settings settings() {
        return jdbc.queryForObject("""
            SELECT graduation_from,graduation_until,alert_students FROM rag_gap_settings WHERE singleton
            """, (rs, i) -> new Settings(rs.getObject(1, LocalDate.class), rs.getObject(2, LocalDate.class), rs.getInt(3)));
    }

    private List<Gap> rows(LocalDate from, LocalDate before, boolean graduationOnly, int threshold) {
        return jdbc.query("""
            SELECT g.id,g.topic_key,COUNT(DISTINCT h.student_key),SUM(h.attempts)
            FROM rag_gap_hits h JOIN rag_gap_groups g ON g.id=h.group_id
            WHERE h.day>=? AND h.day<?
              AND (NOT ? OR g.topic_key IN ('GRADUATION','CAPSTONE','OUTCOMES'))
            GROUP BY g.id,g.topic_key
            HAVING COUNT(DISTINCT h.student_key)>=?
            ORDER BY 3 DESC,4 DESC,g.id LIMIT ?
            """, (rs, i) -> {
                Topic topic = Topic.valueOf(rs.getString(2));
                return new Gap(rs.getObject(1, UUID.class), topic.label, rs.getLong(3), rs.getLong(4), topic.graduation);
            }, from, before, graduationOnly, threshold, ROW_LIMIT);
    }

    private String hash(String value) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }
}
