package vn.tangthu.rag;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

final class RagGapRules {
    enum Topic {
        GRADUATION("Điều kiện và hồ sơ xét tốt nghiệp", true),
        CAPSTONE("Đăng ký và bảo vệ đồ án", true),
        OUTCOMES("Chuẩn đầu ra và minh chứng", true),
        REGISTRATION("Đăng ký học phần và tín chỉ", false),
        LEAVE("Bảo lưu và quay lại học", false),
        WARNING("Cảnh báo học vụ", false),
        FEES("Học phí và lệ phí", false),
        OTHER("Quy định học vụ khác", false);

        final String label;
        final boolean graduation;
        Topic(String label, boolean graduation) {
            this.label = label;
            this.graduation = graduation;
        }
    }

    private RagGapRules() {}

    static String normalized(String question) {
        return Normalizer.normalize(question.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd')
                .replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    static String exactKeyText(String question) {
        return Normalizer.normalize(question.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").strip();
    }

    static Topic topic(String question) {
        String q = normalized(question);
        if (q.contains("do an") || q.contains("bao ve khoa luan") || q.contains("khoa luan")) return Topic.CAPSTONE;
        if (q.contains("chuan dau ra") || q.contains("minh chung")) return Topic.OUTCOMES;
        if (q.contains("tot nghiep") || q.contains("ra truong")) return Topic.GRADUATION;
        if (q.contains("bao luu") || q.contains("nghi hoc") || q.contains("quay lai hoc")) return Topic.LEAVE;
        if (q.contains("canh bao hoc vu") || q.contains("canh cao hoc vu")) return Topic.WARNING;
        if (q.contains("hoc phi") || q.contains("le phi")) return Topic.FEES;
        if (q.contains("dang ky hoc") || q.contains("tin chi") || q.contains("thoi khoa bieu")) return Topic.REGISTRATION;
        return Topic.OTHER;
    }

    record Week(LocalDate from, LocalDate before) {}
    static Week weeklyWindow(LocalDate today) {
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        boolean weekend = today.getDayOfWeek().getValue() >= DayOfWeek.SATURDAY.getValue();
        return weekend ? new Week(monday, monday.plusWeeks(1)) : new Week(monday.minusWeeks(1), monday);
    }

    static boolean active(LocalDate today, LocalDate from, LocalDate until) {
        return from != null && until != null && !today.isBefore(from) && !today.isAfter(until);
    }
}
