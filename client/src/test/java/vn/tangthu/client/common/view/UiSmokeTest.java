package vn.tangthu.client.common.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import vn.tangthu.client.account.view.LoginPanel;

class UiSmokeTest {
    @Test
    void escEscapesHtmlCharacters() {
        assertEquals("", Ui.esc(null));
        assertEquals("&lt;b&gt;A &amp; &quot;B&quot;&lt;/b&gt;", Ui.esc("<b>A & \"B\"</b>"));
    }

    @Test
    void wrapLayoutWrapsIntoMultipleRowsWhenWidthIsConstrained() {
        JPanel container = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 8));
        JButton b1 = new JButton("Câu hỏi thứ nhất khá dài");
        JButton b2 = new JButton("Câu hỏi thứ hai khá dài");
        b1.setPreferredSize(new Dimension(180, 30));
        b2.setPreferredSize(new Dimension(180, 30));
        container.add(b1);
        container.add(b2);
        container.setSize(220, 400);

        Dimension preferred = container.getPreferredSize();
        assertTrue(preferred.height >= 30 * 2 + 8 * 3,
                "Expected wrapped height across 2 rows, got: " + preferred.height);
    }

    @Test
    void flatLafThemeAndComponentsInitializeCleanly() throws Exception {
        if (GraphicsEnvironment.isHeadless()) return;

        SwingUtilities.invokeAndWait(() -> {
            Ui.installTheme();
            assertNotNull(Ui.card(new BorderLayout(), 12));
            assertNotNull(Ui.primaryButton("Lưu"));
            assertNotNull(Ui.dangerButton("Xóa"));
            assertNotNull(Ui.subtleButton("Hủy"));
            assertNotNull(Ui.badge("UP", Ui.SUCCESS_BG, Ui.SUCCESS_FG));
            assertNotNull(new LoginPanel("localhost", 9090, s -> {}));
        });
    }
}
