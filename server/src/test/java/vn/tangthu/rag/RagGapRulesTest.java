package vn.tangthu.rag;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static vn.tangthu.rag.RagGapRules.Topic.*;

class RagGapRulesTest {
    @Test
    void recognizesGraduationCapstoneAndOtherStudentTopics() {
        assertThat(RagGapRules.topic("Hồ sơ xét tốt nghiệp cần những gì?")).isEqualTo(GRADUATION);
        assertThat(RagGapRules.topic("Dang ky do an tot nghiep o dau?")).isEqualTo(CAPSTONE);
        assertThat(RagGapRules.topic("Chứng chỉ chuẩn đầu ra nộp ở đâu?")).isEqualTo(OUTCOMES);
        assertThat(RagGapRules.topic("Nên đăng ký học phần nào?")).isEqualTo(REGISTRATION);
        assertThat(RagGapRules.topic("Học phí này phải đóng khi nào?")).isEqualTo(FEES);
        assertThat(RagGapRules.topic("Hôm nay là ngày gì?")).isEqualTo(OTHER);
    }

    @Test
    void exactDuplicateNormalizationKeepsVietnameseToneDistinctions() {
        assertThat(RagGapRules.exactKeyText("  ĐỒ   ÁN, cơ bản? "))
                .isEqualTo(RagGapRules.exactKeyText("đồ án cơ bản"));
        assertThat(RagGapRules.exactKeyText("học phí")).isNotEqualTo(RagGapRules.exactKeyText("hoc phi"));
    }

    @Test
    void publishesWeeklyWindowAtWeekendAndKeepsItAfterMonday() {
        var next = new RagGapRules.Week(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 21));
        assertThat(RagGapRules.weeklyWindow(LocalDate.of(2026, 12, 19))).isEqualTo(next);
        assertThat(RagGapRules.weeklyWindow(LocalDate.of(2026, 12, 20))).isEqualTo(next);
        assertThat(RagGapRules.weeklyWindow(LocalDate.of(2026, 12, 21))).isEqualTo(next);
        assertThat(RagGapRules.weeklyWindow(LocalDate.of(2026, 12, 18))).isNotEqualTo(next);
    }

    @Test
    void graduationWindowIsInclusiveAndCanBeDisabled() {
        LocalDate start = LocalDate.of(2026, 12, 18);
        LocalDate end = start.plusDays(3);
        assertThat(RagGapRules.active(start, null, null)).isFalse();
        assertThat(RagGapRules.active(start.minusDays(1), start, end)).isFalse();
        assertThat(RagGapRules.active(start, start, end)).isTrue();
        assertThat(RagGapRules.active(end, start, end)).isTrue();
        assertThat(RagGapRules.active(end.plusDays(1), start, end)).isFalse();
    }
}
