package vn.tangthu.rag;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.content.service.DocumentService;
import vn.tangthu.rag.RagTypes.Citation;
import vn.tangthu.rag.RagTypes.Match;
import vn.tangthu.rag.RagTypes.Reply;

@Service
class RagService {
    static final String NO_EVIDENCE = "Không tìm thấy căn cứ đủ rõ trong tài liệu đã lập chỉ mục.";
    private final DocumentService docs;
    private final RagIndex index;
    private final OllamaRagModel model;
    private final double maxDistance;

    RagService(DocumentService docs, RagIndex index, OllamaRagModel model,
               @Value("${rag.max-distance}") double maxDistance) {
        if (!Double.isFinite(maxDistance) || maxDistance <= 0 || maxDistance > 2)
            throw new IllegalArgumentException("rag.max-distance phải > 0 và <= 2.");
        this.docs = docs;
        this.index = index;
        this.model = model;
        this.maxDistance = maxDistance;
    }

    int indexPdf(UUID id) throws IOException {
        var doc = docs.file(id);
        if (!"application/pdf".equals(doc.mimeType())) throw ApiException.validation("RAG chỉ nhận PDF có lớp chữ.");
        var bytes = doc.resource().getContentAsByteArray();
        if (bytes.length > DocumentService.MAX_BYTES) throw ApiException.validation("PDF vượt quá 20 MB.");
        var passages = PdfPassages.extract(bytes);
        if (passages.isEmpty()) throw ApiException.validation("PDF không có lớp chữ; OCR chưa được hỗ trợ.");
        var vectors = new ArrayList<float[]>();
        for (int i = 0; i < passages.size(); i += 16) {
            var batch = passages.subList(i, Math.min(i + 16, passages.size())).stream()
                    .map(RagTypes.Passage::text).toList();
            var embedded = model.embed(batch, 50);
            if (!vectors.isEmpty() && embedded.getFirst().length != vectors.getFirst().length)
                throw new ApiException("RAG_MODEL_CHANGED", "Kích thước embedding thay đổi; hãy lập chỉ mục lại.");
            vectors.addAll(embedded);
        }
        index.replace(id, model.modelKey(), passages, vectors);
        return passages.size();
    }

    Reply ask(String question) { return ask(question, ignored -> {}); }

    Reply ask(String question, java.util.function.Consumer<float[]> onGap) {
        if (!index.hasCorpus(model.modelKey())) {
            onGap.accept(null);
            return new Reply("NO_CORPUS", "Chưa có PDF được lập chỉ mục. Hãy liên hệ giáo vụ.", List.of());
        }
        var embedding = model.embed(List.of(question), 12).getFirst();
        var matches = index.nearest(model.modelKey(), embedding, maxDistance);
        var reply = matches.isEmpty() ? abstain() : grounded(model.answer(question, matches), matches);
        if ("NO_EVIDENCE".equals(reply.status())) onGap.accept(embedding);
        return reply;
    }

    String modelKey() { return model.modelKey(); }

    static Reply grounded(JsonNode output, List<Match> matches) {
        if (output == null || !output.isObject()) return abstain();
        var answer = output.path("answer");
        var refs = output.path("citations");
        if (!answer.isTextual() || answer.textValue().isBlank() || answer.textValue().length() > 3000
                || !refs.isArray() || refs.isEmpty() || refs.size() > 4) return abstain();
        List<Citation> sources = new ArrayList<>();
        var seen = new HashSet<Integer>();
        for (JsonNode ref : refs) {
            var key = ref.path("id");
            var quote = ref.path("quote");
            if (!key.isIntegralNumber() || !key.canConvertToInt() || !quote.isTextual()) return abstain();
            int id = key.intValue();
            String excerpt = PdfPassages.clean(quote.textValue());
            if (id < 1 || id > matches.size() || excerpt.length() < 12 || excerpt.length() > 400) return abstain();
            var match = matches.get(id - 1);
            if (!match.text().contains(excerpt)) return abstain();
            if (seen.add(id)) sources.add(new Citation(match.documentId(), match.title(), match.page(), excerpt));
        }
        return new Reply("ANSWERED", answer.textValue().strip(), List.copyOf(sources));
    }

    private static Reply abstain() { return new Reply("NO_EVIDENCE", NO_EVIDENCE, List.of()); }
}
