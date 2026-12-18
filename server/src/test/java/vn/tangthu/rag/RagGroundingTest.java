package vn.tangthu.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import vn.tangthu.rag.RagTypes.Match;

import static org.assertj.core.api.Assertions.assertThat;

class RagGroundingTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID DOC = UUID.randomUUID();
    private static final String EVIDENCE = "Sinh viên được phép đăng ký tối đa 25 tín chỉ trong một học kỳ.";
    private static final Match DOC_MATCH = new Match(DOC, "Quy chế học vụ", 7, EVIDENCE);

    @Test
    void copiesDocumentAndPageFromRetrievalNotTheModel() throws Exception {
        var reply = RagService.grounded(JSON.readTree("""
            {"answer":"Tối đa 25 tín chỉ.", "citations":[
                {"id":1,"quote":"tối đa 25 tín chỉ trong một học kỳ","page":99,"title":"Sai"}
            ]}
            """), List.of(DOC_MATCH));
        assertThat(reply.status()).isEqualTo("ANSWERED");
        assertThat(reply.citations()).hasSize(1);
        var citation = reply.citations().getFirst();
        assertThat(citation.documentId()).isEqualTo(DOC);
        assertThat(citation.page()).isEqualTo(7);
        assertThat(citation.title()).isEqualTo("Quy chế học vụ");
        assertThat(citation.excerpt()).isEqualTo("tối đa 25 tín chỉ trong một học kỳ");
    }

    @Test
    void refusesInventedQuoteUnknownIdAndUnsupportedAnswer() throws Exception {
        for (String bad : List.of(
                "{\"answer\":\"Sai\",\"citations\":[{\"id\":1,\"quote\":\"tối đa 50 tín chỉ trong một học kỳ\"}]}",
                "{\"answer\":\"Sai\",\"citations\":[{\"id\":2,\"quote\":\"tối đa 25 tín chỉ trong một học kỳ\"}]}",
                "{\"answer\":\"Sai\",\"citations\":[{\"id\":\"1\",\"quote\":\"tối đa 25 tín chỉ trong một học kỳ\"}]}",
                "{\"answer\":\"Sai\",\"citations\":[]}", "null")) {
            var reply = RagService.grounded(JSON.readTree(bad), List.of(DOC_MATCH));
            assertThat(reply.status()).isEqualTo("NO_EVIDENCE");
            assertThat(reply.citations()).isEmpty();
            assertThat(reply.answer()).isEqualTo(RagService.NO_EVIDENCE);
        }
    }

    @Test
    void skipsModelWhenCorpusEmptyAndSkipsGenerationWhenNotRelevant() {
        class EmptyIndex extends RagIndex {
            boolean hasData;
            EmptyIndex() { super(null); }
            @Override boolean hasCorpus(String key) { return hasData; }
            @Override List<Match> nearest(String key, float[] vector, double threshold) { return List.of(); }
        }
        class ModelSpy extends OllamaRagModel {
            int embeddingCalls;
            ModelSpy() { super(JSON, "http://127.0.0.1:1", "test", "test"); }
            @Override List<float[]> embed(List<String> inputs, int seconds) {
                embeddingCalls++;
                return List.of(new float[]{1, 0});
            }
            @Override com.fasterxml.jackson.databind.JsonNode answer(String q, List<Match> matches) {
                throw new AssertionError("Should not generate without retrieved evidence");
            }
        }
        var index = new EmptyIndex();
        var model = new ModelSpy();
        var rag = new RagService(null, index, model, .45);
        assertThat(rag.ask("Thử việc bao lâu?").status()).isEqualTo("NO_CORPUS");
        assertThat(model.embeddingCalls).isZero();
        index.hasData = true;
        assertThat(rag.ask("Có bán vé máy bay không?").status()).isEqualTo("NO_EVIDENCE");
        assertThat(model.embeddingCalls).isOne();
    }

    @Test
    void extractsRealDemoPdfRespectingPageBoundaries() throws Exception {
        var fixture = new ClassPathResource("db/demo/so-tay-hoc-vu-demo.pdf");
        var chunks = PdfPassages.extract(fixture.getContentAsByteArray());
        assertThat(chunks).isNotEmpty();
        assertThat(chunks.getFirst().page()).isEqualTo(1);
        assertThat(chunks.stream().map(RagTypes.Passage::page).distinct().count()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(c -> {
            assertThat(c.page()).isPositive();
            assertThat(c.text()).isNotBlank().hasSizeLessThanOrEqualTo(900);
        });
    }

    @Test
    void normalizesVietnameseAndDoesNotJoinPages() {
        var first = PdfPassages.split(3, "  Ho\u0323c   vu\u0323.\n");
        var second = PdfPassages.split(4, "Trang kế tiếp.");
        assertThat(first).containsExactly(new RagTypes.Passage(3, "Học vụ."));
        assertThat(second).containsExactly(new RagTypes.Passage(4, "Trang kế tiếp."));
    }
}
