package vn.tangthu.client.chat.view;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import vn.tangthu.client.chat.controller.ChatController;
import vn.tangthu.client.chat.model.ConversationDetail;
import vn.tangthu.client.chat.model.ConversationSummary;
import vn.tangthu.client.chat.model.Message;
import vn.tangthu.client.chat.model.RagReply;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.FileOpener;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;
import vn.tangthu.client.common.view.WrapLayout;
import vn.tangthu.client.content.controller.DocumentController;
import vn.tangthu.client.content.controller.TopicController;
import vn.tangthu.client.content.model.DownloadedFile;
import vn.tangthu.client.content.model.QuestionButton;
import vn.tangthu.client.content.model.Topic;

/**
 * M2 · Hỏi đáp — bố cục ba cột cố định, mở/đóng tài liệu không làm xê dịch:
 * <ul>
 *   <li>Trái: lịch sử hội thoại (UC06).</li>
 *   <li>Giữa: các lượt hỏi – đáp; chọn chủ đề và các nút câu hỏi nằm trong cùng khung chat (UC05).</li>
 *   <li>Phải: cột nguồn — bấm vào nguồn để tải tệp gốc qua socket, PDF hiện đúng trang trích dẫn (UC08).</li>
 * </ul>
 */
public class ChatPanel extends JPanel implements Refreshable {
    private static final int HISTORY_PAGE_SIZE = 3;
    private static final String STYLE_QUESTION_CHIP =
            "arc: 16; background: #FFFFFF; foreground: #0F172A; hoverBackground: #EBF2F8; "
                    + "pressedBackground: #DCE8F4; borderColor: #C8D6E5; borderWidth: 1; margin: 5,12,5,12";

    private final ChatController chat;
    private final TopicController topics;
    private final DocumentController documents;

    private final DefaultListModel<ConversationSummary> history = new DefaultListModel<>();
    private final JButton loadMoreHistory = Ui.subtleButton("Tải thêm");
    private final JLabel historyStatus = Ui.mutedLabel("");
    private final JList<ConversationSummary> historyList = new JList<>(history) {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }
    };
    private final JEditorPane transcript = new JEditorPane("text/html", "");
    private final JLabel heading = Ui.sectionTitle("Hội thoại mới");
    private final JComboBox<Topic> topicBox = new JComboBox<>();
    private final JLabel questionCountLabel = Ui.mutedLabel("");
    private final JPanel questionButtons = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 8));
    private final JScrollPane questionScroll = new JScrollPane(questionButtons,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final JTextField ragQuestion = Ui.placeholder(new JTextField(), "Gõ câu hỏi về quy chế học vụ…");
    private final JButton ragSend = Ui.primaryButton("Hỏi AI");
    private final JLabel ragNotice = Ui.mutedLabel("AI trích nguồn từ PDF đã lập chỉ mục; lượt hỏi AI không lưu lịch sử.");
    private long viewVersion;
    private final SourcePanel source = new SourcePanel();
    private final StringBuilder html = new StringBuilder();
    private UUID conversationId;
    private boolean loadingHistory;
    private boolean historyRequestInProgress;
    private boolean loadingTopics;

    public ChatPanel(ChatController chat, TopicController topics, DocumentController documents) {
        super(new BorderLayout(12, 12));
        this.chat = chat;
        this.topics = topics;
        this.documents = documents;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 12);

        add(buildHistory(), BorderLayout.WEST);

        add(buildTranscript(), BorderLayout.CENTER);

        add(source, BorderLayout.EAST);

        newConversation();
    }

    @Override
    public void refreshOnShow() {
        reloadTopics();
        reloadHistory();
    }

    // ---------- trái: lịch sử ----------
    private JPanel buildHistory() {
        JPanel card = Ui.card(new BorderLayout(0, 10), 12);
        card.setPreferredSize(new Dimension(248, 0));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(Ui.sectionTitle("Lịch sử hỏi đáp"), BorderLayout.NORTH);
        JButton fresh = Ui.primaryButton("+ Hội thoại mới");
        fresh.addActionListener(e -> {
            historyList.clearSelection();
            newConversation();
        });
        top.add(fresh, BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        historyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historyList.setBackground(Ui.SURFACE);
        historyList.setCellRenderer(new HistoryRenderer());
        historyList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || loadingHistory) return;
            ConversationSummary c = historyList.getSelectedValue();
            if (c != null) openConversation(c.id());
        });
        JScrollPane s = new JScrollPane(historyList, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        s.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xEEF2F6)));
        card.add(s, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.setOpaque(false);
        footer.add(historyStatus, BorderLayout.CENTER);
        loadMoreHistory.setVisible(false);
        loadMoreHistory.addActionListener(e -> loadMoreHistory());
        footer.add(loadMoreHistory, BorderLayout.EAST);
        card.add(footer, BorderLayout.SOUTH);
        return card;
    }

    // ---------- giữa: hội thoại ----------
    private JPanel buildTranscript() {
        JPanel card = Ui.card(new BorderLayout(0, 8), 12);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xEEF2F6)),
                BorderFactory.createEmptyBorder(0, 0, 8, 0)));
        top.add(heading, BorderLayout.CENTER);
        card.add(top, BorderLayout.NORTH);

        transcript.setEditable(false);
        transcript.setBackground(Ui.SURFACE);
        transcript.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        transcript.addHyperlinkListener(e -> {
            if (e.getEventType() != HyperlinkEvent.EventType.ACTIVATED) return;
            String[] parts = e.getDescription().split(":");      // doc:<uuid>:<trang>
            if (parts.length == 3 && parts[0].equals("doc")) {
                openSource(UUID.fromString(parts[1]), Integer.parseInt(parts[2]));
            }
        });
        JScrollPane scroll = new JScrollPane(transcript);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        card.add(scroll, BorderLayout.CENTER);
        card.add(buildQuestions(), BorderLayout.SOUTH);
        return card;
    }

    // ---------- bên trong khung chat: chủ đề ở trên, các nút câu hỏi bọc dòng ở dưới ----------
    private JPanel buildQuestions() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setOpaque(false);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xEEF2F6)),
                BorderFactory.createEmptyBorder(10, 0, 0, 0)));

        JPanel topicRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        topicRow.setOpaque(false);
        JLabel lbl = new JLabel("Chủ đề");
        lbl.setFont(lbl.getFont().deriveFont(Font.BOLD));
        lbl.setForeground(Ui.TEXT_PRIMARY);
        topicRow.add(lbl);
        topicBox.setPreferredSize(new Dimension(300, 32));
        topicRow.add(topicBox);
        topicRow.add(questionCountLabel);
        card.add(topicRow, BorderLayout.NORTH);
        topicBox.addActionListener(e -> {
            if (!loadingTopics) reloadQuestions();
        });

        questionButtons.setBackground(Ui.SURFACE);
        questionScroll.setPreferredSize(new Dimension(0, 118));
        questionScroll.setBorder(null);
        questionScroll.getVerticalScrollBar().setUnitIncrement(20);
        card.add(questionScroll, BorderLayout.CENTER);
        JPanel composer = new JPanel(new BorderLayout(8, 4));
        composer.setOpaque(false);
        composer.add(ragQuestion, BorderLayout.CENTER);
        composer.add(ragSend, BorderLayout.EAST);
        composer.add(ragNotice, BorderLayout.SOUTH);
        ragQuestion.addActionListener(e -> askRag());
        ragSend.addActionListener(e -> askRag());
        card.add(composer, BorderLayout.SOUTH);
        return card;
    }

    private void reloadTopics() {
        Topic current = (Topic) topicBox.getSelectedItem();
        UUID selectedTopicId = current == null ? null : current.id();
        Async.run(this, topics::list, list -> {
            loadingTopics = true;
            topicBox.removeAllItems();
            int match = -1;
            for (int i = 0; i < list.size(); i++) {
                Topic t = list.get(i);
                topicBox.addItem(t);
                if (t.id().equals(selectedTopicId)) match = i;
            }
            if (!list.isEmpty()) {
                topicBox.setSelectedIndex(match >= 0 ? match : 0);
            }
            loadingTopics = false;
            if (list.isEmpty()) {
                showButtons(List.of());
            } else {
                reloadQuestions();
            }
        });
    }

    private void reloadQuestions() {
        Topic t = (Topic) topicBox.getSelectedItem();
        if (t == null) {
            showButtons(List.of());
            return;
        }
        Async.run(this, () -> topics.questions(t.id()), this::showButtons);
    }

    private void showButtons(List<QuestionButton> list) {
        questionButtons.removeAll();
        questionCountLabel.setText(list.isEmpty() ? "" : "(" + list.size() + " câu hỏi)");
        if (list.isEmpty()) {
            questionButtons.add(Ui.mutedLabel("Chủ đề này chưa có câu hỏi."));
        }
        for (QuestionButton q : list) {
            JButton b = new JButton(q.content());
            b.putClientProperty(FlatClientProperties.STYLE, STYLE_QUESTION_CHIP);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.addActionListener(e -> ask(q));
            questionButtons.add(b);
        }
        questionButtons.revalidate();
        questionButtons.repaint();
        SwingUtilities.invokeLater(() -> questionScroll.getVerticalScrollBar().setValue(0));
    }

    private void setQuestionButtonsEnabled(boolean enabled) {
        for (Component c : questionButtons.getComponents()) {
            if (c instanceof JButton b) b.setEnabled(enabled);
        }
    }

    // ---------- hành động ----------
    private void ask(QuestionButton q) {
        setQuestionButtonsEnabled(false);
        Async.run(this, () -> chat.ask(q.id(), conversationId), r -> {
            setQuestionButtonsEnabled(true);
            boolean isNew = conversationId == null;
            conversationId = r.conversationId();
            append(r.message());
            if (isNew) {
                heading.setText(q.content());
            }
            if (isNew) reloadHistory();
            else incrementHistoryCount(conversationId);
        }, err -> {
            setQuestionButtonsEnabled(true);
            Async.showError(this, err);
            // UC05 ngoại lệ 4a: câu hỏi vừa bị giáo vụ ẩn → tải lại các nút của chủ đề
            if ("QUESTION_NOT_FOUND".equals(err.getCode())) reloadQuestions();
        });
    }

    private void askRag() {
        String question = ragQuestion.getText().strip();
        if (!ragSend.isEnabled() || question.isBlank()) return;
        if (question.length() > 1000) {
            Ui.info(this, "Câu hỏi tối đa 1000 ký tự.");
            return;
        }
        long version = viewVersion;
        ragSend.setEnabled(false);
        ragNotice.setText("Đang tra cứu tài liệu…");
        Async.run(this, () -> chat.askRag(question), reply -> {
            ragSend.setEnabled(true);
            ragNotice.setText("AI trích nguồn từ PDF đã lập chỉ mục; lượt hỏi AI không lưu lịch sử.");
            if (version != viewVersion) return;
            if (ragQuestion.getText().strip().equals(question)) ragQuestion.setText("");
            appendRag(question, reply);
        }, err -> {
            ragSend.setEnabled(true);
            ragNotice.setText("Không tra cứu được. Bạn có thể thử lại.");
            if (version == viewVersion) Async.showError(this, err);
        });
    }

    private void appendRag(String question, RagReply reply) {
        html.append("<table width='100%' cellpadding='8' bgcolor='#E8F2ED'><tr><td><b>")
            .append(Ui.esc(question)).append("</b></td></tr></table>")
            .append("<table width='100%' cellpadding='10' bgcolor='#F8FAFC'><tr><td>")
            .append("<b>Trợ lý tra cứu</b><br>")
            .append(Ui.esc(reply.answer()).replace("\n", "<br>"));
        for (RagReply.Citation c : reply.citations()) {
            html.append("<br><br><a href='doc:").append(c.documentId()).append(':').append(c.page()).append("'>")
                .append(Ui.esc(c.title())).append(" — trang ").append(c.page()).append("</a><br>")
                .append(Ui.esc(c.excerpt()));
        }
        html.append("</td></tr></table><br>");
        render("");
    }

    private void newConversation() {
        viewVersion++;
        conversationId = null;
        heading.setText("Hội thoại mới");
        html.setLength(0);
        render("<div style='background:#F8FAFC;border:1px solid #E2E8F0;padding:12px 14px;color:#475569'>"
                + "Chọn một <b>chủ đề</b> rồi bấm <b>câu hỏi</b> ở khung bên dưới. "
                + "Mỗi câu trả lời do giáo vụ khoa soạn sẵn, kèm <b>tài liệu nguồn và số trang</b> để bạn tự kiểm chứng."
                + "</div>");
    }

    private void openConversation(UUID id) {
        long version = ++viewVersion;
        Async.run(this, () -> chat.conversation(id), (ConversationDetail d) -> {
            if (version != viewVersion) return;
            conversationId = d.id();
            heading.setText(d.title());
            html.setLength(0);
            d.messages().forEach(this::appendNoRender);
            render("");
        });
    }

    private void reloadHistory() {
        loadHistoryPage(0, false);
    }

    private void loadMoreHistory() {
        if (historyRequestInProgress || !loadMoreHistory.isVisible()) return;
        loadHistoryPage((history.size() + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE, true);
    }

    private void loadHistoryPage(int pageNumber, boolean append) {
        if (historyRequestInProgress) return;
        historyRequestInProgress = true;
        loadMoreHistory.setEnabled(false);
        UUID selectedId = historyList.getSelectedValue() == null ? null : historyList.getSelectedValue().id();
        Async.run(this, () -> chat.conversations(pageNumber, HISTORY_PAGE_SIZE), result -> {
            loadingHistory = true;
            if (!append) history.clear();
            result.items().forEach(history::addElement);
            for (int i = 0; i < history.size(); i++) {
                UUID id = history.get(i).id();
                if (id.equals(conversationId) || (selectedId != null && id.equals(selectedId))) {
                    historyList.setSelectedIndex(i);
                    break;
                }
            }
            loadingHistory = false;
            historyRequestInProgress = false;
            loadMoreHistory.setEnabled(true);
            boolean hasMore = history.size() < result.total();
            loadMoreHistory.setVisible(hasMore);
            historyStatus.setText(result.total() == 0 ? "Chưa có hội thoại."
                    : "Đang xem " + history.size() + " / " + result.total());
        }, error -> {
            historyRequestInProgress = false;
            loadMoreHistory.setEnabled(true);
            if (!append) loadMoreHistory.setVisible(!history.isEmpty());
            Async.showError(this, error);
        });
    }

    private void incrementHistoryCount(UUID id) {
        for (int i = 0; i < history.size(); i++) {
            ConversationSummary summary = history.get(i);
            if (summary.id().equals(id)) {
                history.set(i, new ConversationSummary(summary.id(), summary.title(), summary.createdAt(),
                        summary.messageCount() + 1));
                historyList.setSelectedIndex(i);
                return;
            }
        }
    }

    /** UC08: PDF hiện ở cột nguồn, mở đúng trang trích dẫn; DOCX mở bằng ứng dụng ngoài. */
    private void openSource(UUID documentId, int page) {
        source.loading("Nguồn — trang " + page);
        Async.run(this, () -> {
            DownloadedFile file = documents.download(documentId);
            int pages = "application/pdf".equals(file.mimeType()) ? CitationPdfViewer.pageCount(file.content()) : 0;
            return new LoadedSource(file, pages);
        }, loaded -> {
            if (loaded.pageCount() > 0) {
                source.show(loaded.file(), loaded.pageCount(), page);
            } else {
                source.clear();
                FileOpener.open(this, loaded.file(), page);
            }
        }, err -> {
            source.clear();
            Async.showError(this, err);
        });
    }

    private record LoadedSource(DownloadedFile file, int pageCount) {}

    private void append(Message m) {
        appendNoRender(m);
        render("");
    }

    private void appendNoRender(Message m) {
        html.append("<table width='100%' cellpadding='0' cellspacing='0'><tr><td align='right'>")
            .append("<table cellpadding='10' bgcolor='#1F4E79'><tr><td><font color='white'><b>")
            .append(Ui.esc(m.question().content())).append("</b></font></td></tr></table>")
            .append("</td></tr></table>")
            .append("<table width='100%' cellpadding='12' bgcolor='#F8FAFC' ")
            .append("style='margin-top:6px;margin-bottom:16px;border:1px solid #E2E8F0'>")
            .append("<tr><td style='color:#0F172A;line-height:1.4'>")
            .append(Ui.esc(m.answer()).replace("\n", "<br>"));
        if (m.source() != null) {
            html.append("<br><br><font color='#64748B'>Nguồn: </font><a style='color:#1F4E79;font-weight:bold' href='doc:")
                .append(m.source().documentId()).append(':').append(m.source().page()).append("'>")
                .append(Ui.esc(m.source().title())).append(" — trang ").append(m.source().page()).append("</a>");
        }
        html.append("<br><font size='2' color='#94A3B8'>").append(Ui.date(m.sentAt())).append("</font></td></tr></table>");
    }

    private void render(String extra) {
        transcript.setText("<html><body style='font-family:sans-serif;padding:4px 8px;background:#FFFFFF'>"
                + html + extra + "</body></html>");
        SwingUtilities.invokeLater(() -> transcript.setCaretPosition(transcript.getDocument().getLength()));
    }

    /** Renderer hai dòng dùng JLabel thuần để tiêu đề dài tự rút gọn dấu "…", không cắt ngang chữ. */
    private static final class HistoryRenderer extends JPanel implements ListCellRenderer<ConversationSummary> {
        private final JLabel titleLabel = new JLabel();
        private final JLabel metaLabel = new JLabel();

        HistoryRenderer() {
            super(new BorderLayout(0, 3));
            setOpaque(true);
            titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD));
            metaLabel.setFont(metaLabel.getFont().deriveFont(Math.max(11f, metaLabel.getFont().getSize2D() - 1.5f)));
            add(titleLabel, BorderLayout.NORTH);
            add(metaLabel, BorderLayout.SOUTH);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xEEF2F6)),
                    BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends ConversationSummary> list,
                                                      ConversationSummary c, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            titleLabel.setText(c.title());
            metaLabel.setText(Ui.date(c.createdAt()) + " · " + c.messageCount() + " câu");
            setBackground(isSelected ? Ui.PRIMARY_SOFT : Ui.SURFACE);
            titleLabel.setForeground(isSelected ? Ui.PRIMARY : Ui.TEXT_PRIMARY);
            metaLabel.setForeground(isSelected ? Ui.PRIMARY : Ui.TEXT_MUTED);
            return this;
        }
    }
}
