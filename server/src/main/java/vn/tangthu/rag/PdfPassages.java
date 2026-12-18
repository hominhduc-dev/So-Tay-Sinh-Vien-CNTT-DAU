package vn.tangthu.rag;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.rag.RagTypes.Passage;

final class PdfPassages {
    private PdfPassages() {}

    static List<Passage> extract(byte[] bytes) throws IOException {
        try (var pdf = Loader.loadPDF(bytes)) {
            if (pdf.getNumberOfPages() > 250) throw ApiException.validation("RAG nhận tối đa 250 trang mỗi PDF.");
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<Passage> result = new ArrayList<>();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                result.addAll(split(page, stripper.getText(pdf)));
                if (result.size() > 600) throw ApiException.validation("PDF tạo quá 600 đoạn; hãy chia nhỏ tài liệu.");
            }
            return List.copyOf(result);
        }
    }

    static List<Passage> split(int page, String value) {
        String s = clean(value);
        List<Passage> result = new ArrayList<>();
        for (int i = 0; i < s.length();) {
            int end = Math.min(i + 900, s.length());
            if (end < s.length()) {
                int wordEnd = s.lastIndexOf(' ', end);
                if (wordEnd > i + 600) end = wordEnd;
                else if (Character.isHighSurrogate(s.charAt(end - 1))) end--;
            }
            String chunk = s.substring(i, end).strip();
            if (!chunk.isEmpty()) result.add(new Passage(page, chunk));
            if (end == s.length()) break;
            int start = end - 120;
            int wordStart = s.indexOf(' ', start);
            i = wordStart >= 0 && wordStart < end ? wordStart + 1 : start;
            if (Character.isLowSurrogate(s.charAt(i))) i++;
        }
        return result;
    }

    static String clean(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFC).replaceAll("[\\p{Z}\\s]+", " ").strip();
    }
}
