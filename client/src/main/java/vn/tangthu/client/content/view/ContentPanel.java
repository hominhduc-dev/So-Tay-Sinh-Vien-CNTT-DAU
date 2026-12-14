package vn.tangthu.client.content.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;
import vn.tangthu.client.content.controller.DocumentController;
import vn.tangthu.client.content.controller.QuestionController;
import vn.tangthu.client.content.controller.TopicController;
import vn.tangthu.client.content.model.Document;
import vn.tangthu.client.content.model.Question;
import vn.tangthu.client.content.model.Topic;

/** Giáo vụ soạn nội dung: chủ đề (UC22) và câu hỏi – câu trả lời gắn nguồn (UC23). */
public class ContentPanel extends JPanel implements Refreshable {
    private final TopicController topics;
    private final QuestionController questions;
    private final DocumentController documents;
    private final boolean readOnly;

    private final DefaultListModel<Topic> topicModel = new DefaultListModel<>();
    private final JList<Topic> topicList = new JList<>(topicModel);
    private final QuestionTable questionModel = new QuestionTable();
    private final JTable questionTable = new JTable(questionModel);

    private final JButton addTopicBtn = Ui.primaryButton("Thêm");
    private final JButton editTopicBtn = Ui.subtleButton("Sửa");
    private final JButton delTopicBtn = Ui.dangerButton("Xóa");

    private final JTextField content = Ui.placeholder(new JTextField(), "Nhập nội dung câu hỏi…");
    private final JTextArea answer = new JTextArea(6, 40);
    private final JComboBox<Document> document = new JComboBox<>();
    private final JSpinner page = new JSpinner(new SpinnerNumberModel(1, 1, 9999, 1));
    private final JSpinner order = new JSpinner(new SpinnerNumberModel(0, 0, 9999, 1));
    private final JCheckBox active = new JCheckBox("Hiển thị cho sinh viên", true);
    private final JLabel formTitle = Ui.sectionTitle("Thêm câu hỏi vào chủ đề đang chọn");
    private final JButton freshBtn = Ui.subtleButton("Câu hỏi mới");
    private final JButton hideBtn = Ui.dangerButton("Ẩn câu hỏi");
    private final JButton saveBtn = Ui.primaryButton("Lưu");
    private UUID editingId;

    public ContentPanel(TopicController topics, QuestionController questions, DocumentController documents) {
        this(topics, questions, documents, false);
    }

    public ContentPanel(TopicController topics, QuestionController questions, DocumentController documents,
                        boolean readOnly) {
        super(new BorderLayout(12, 12));
        this.topics = topics;
        this.questions = questions;
        this.documents = documents;
        this.readOnly = readOnly;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 12);

        add(buildTopics(), BorderLayout.WEST);
        if (readOnly) {
            add(buildQuestions(), BorderLayout.CENTER);
        } else {
            JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, buildQuestions(), buildForm());
            split.setResizeWeight(0.45);
            split.setBorder(null);
            split.setDividerSize(8);
            split.setOpaque(false);
            add(split, BorderLayout.CENTER);
        }

        clearForm();
        updateTopicButtons();
    }

    @Override
    public void refreshOnShow() {
        if (!readOnly) reloadDocuments();
        reloadTopics(null);
    }

    // ---------- chủ đề ----------
    private JPanel buildTopics() {
        JPanel card = Ui.card(new BorderLayout(0, 8), 12);
        card.setPreferredSize(new Dimension(252, 0));
        card.add(Ui.sectionTitle("Chủ đề"), BorderLayout.NORTH);

        topicList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        topicList.setBackground(Ui.SURFACE);
        topicList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                l.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
                if (isSelected) {
                    l.setBackground(Ui.PRIMARY_SOFT);
                    l.setForeground(Ui.PRIMARY);
                    l.setFont(l.getFont().deriveFont(Font.BOLD));
                } else {
                    l.setBackground(Ui.SURFACE);
                    l.setForeground(Ui.TEXT_PRIMARY);
                }
                return l;
            }
        });
        topicList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateTopicButtons();
                reloadQuestions();
                clearForm();
            }
        });
        JScrollPane s = new JScrollPane(topicList);
        s.setBorder(BorderFactory.createLineBorder(new Color(0xE2E8F0)));
        card.add(s, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(1, 3, 6, 0));
        buttons.setOpaque(false);
        if (readOnly) return card;
        addTopicBtn.addActionListener(e -> addTopic());
        editTopicBtn.addActionListener(e -> editTopic());
        delTopicBtn.addActionListener(e -> deleteTopic());
        buttons.add(addTopicBtn);
        buttons.add(editTopicBtn);
        buttons.add(delTopicBtn);
        card.add(buttons, BorderLayout.SOUTH);
        return card;
    }

    private void updateTopicButtons() {
        boolean hasTopic = topicList.getSelectedValue() != null;
        editTopicBtn.setEnabled(hasTopic && !readOnly);
        delTopicBtn.setEnabled(hasTopic && !readOnly);
    }

    private void reloadTopics(UUID select) {
        Topic current = topicList.getSelectedValue();
        UUID keep = select != null ? select : current == null ? null : current.id();
        Async.run(this, topics::list, list -> {
            topicModel.clear();
            list.forEach(topicModel::addElement);
            int idx = 0;
            for (int i = 0; i < list.size(); i++) if (list.get(i).id().equals(keep)) idx = i;
            if (!list.isEmpty()) topicList.setSelectedIndex(idx);
            updateTopicButtons();
        });
    }

    private void addTopic() {
        String name = JOptionPane.showInputDialog(this, "Tên chủ đề mới");
        if (name == null || name.isBlank()) return;
        Async.run(this, () -> topics.create(name.trim(), null), t -> reloadTopics(t.id()));
    }

    private void editTopic() {
        Topic t = topicList.getSelectedValue();
        if (t == null) return;
        String name = JOptionPane.showInputDialog(this, "Đổi tên chủ đề", t.name());
        if (name == null || name.isBlank()) return;
        Async.run(this, () -> topics.update(t.id(), name.trim(), null), x -> reloadTopics(t.id()));
    }

    private void deleteTopic() {
        Topic t = topicList.getSelectedValue();
        if (t == null || !Ui.confirm(this, "Xóa chủ đề \"" + t.name() + "\"? (chỉ xóa được chủ đề chưa có câu hỏi)")) return;
        Async.run(this, () -> {
            topics.delete(t.id());
            return null;
        }, x -> reloadTopics(null));
    }

    // ---------- câu hỏi ----------
    private JPanel buildQuestions() {
        JPanel card = Ui.card(new BorderLayout(0, 8), 12);
        card.add(Ui.sectionTitle("Câu hỏi của chủ đề"), BorderLayout.NORTH);

        questionTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Ui.styleTable(questionTable);
        questionTable.getColumnModel().getColumn(0).setPreferredWidth(420);
        questionTable.getColumnModel().getColumn(1).setPreferredWidth(220);
        questionTable.getColumnModel().getColumn(2).setPreferredWidth(70);
        questionTable.getColumnModel().getColumn(3).setPreferredWidth(90);

        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(SwingConstants.CENTER);
        questionTable.getColumnModel().getColumn(2).setCellRenderer(center);
        questionTable.getColumnModel().getColumn(3).setCellRenderer(Ui.statusCellRenderer(
                v -> "Có".equals(v) ? Ui.SUCCESS_FG : Ui.WARN_FG));

        questionTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int row = questionTable.getSelectedRow();
            if (row >= 0) fillForm(questionModel.rows.get(questionTable.convertRowIndexToModel(row)));
        });
        JScrollPane s = new JScrollPane(questionTable);
        s.setBorder(BorderFactory.createLineBorder(new Color(0xE2E8F0)));
        card.add(s, BorderLayout.CENTER);
        return card;
    }

    private void reloadQuestions() {
        Topic t = topicList.getSelectedValue();
        if (t == null) {
            questionModel.set(List.of());
            return;
        }
        Async.run(this, () -> questions.listForEditor(t.id()), questionModel::set);
    }

    private void reloadDocuments() {
        Document current = (Document) document.getSelectedItem();
        UUID selectedDocId = current == null ? null : current.id();
        Async.run(this, () -> documents.list(null, 0, 100), r -> {
            document.removeAllItems();
            int match = -1;
            List<Document> items = r.items();
            for (int i = 0; i < items.size(); i++) {
                Document d = items.get(i);
                document.addItem(d);
                if (d.id().equals(selectedDocId)) match = i;
            }
            if (match >= 0) {
                document.setSelectedIndex(match);
            }
        });
    }

    // ---------- biểu mẫu ----------
    private JPanel buildForm() {
        JPanel card = Ui.card(new GridBagLayout(), 14);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 6, 5, 6);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.gridx = 0;
        g.gridy = 0;
        g.gridwidth = 4;
        card.add(formTitle, g);
        g.gridwidth = 1;

        content.setPreferredSize(new Dimension(0, 32));
        g.gridy = 1; g.gridx = 0; g.weightx = 0; card.add(new JLabel("Câu hỏi"), g);
        g.gridx = 1; g.gridwidth = 3; g.weightx = 1; card.add(content, g);

        g.gridy = 2; g.gridx = 0; g.gridwidth = 1; g.weightx = 0;
        g.anchor = GridBagConstraints.NORTHWEST; card.add(new JLabel("Câu trả lời"), g);
        answer.setLineWrap(true);
        answer.setWrapStyleWord(true);
        g.gridx = 1; g.gridwidth = 3; g.weightx = 1; g.weighty = 1; g.fill = GridBagConstraints.BOTH;
        card.add(new JScrollPane(answer), g);

        g.weighty = 0; g.fill = GridBagConstraints.HORIZONTAL; g.anchor = GridBagConstraints.WEST;
        page.setPreferredSize(new Dimension(90, 30));
        order.setPreferredSize(new Dimension(100, 30));

        g.gridy = 3; g.gridx = 0; g.gridwidth = 1; g.weightx = 0; card.add(new JLabel("Tài liệu nguồn"), g);
        g.gridx = 1; g.weightx = 1; card.add(document, g);
        g.gridx = 2; g.weightx = 0; card.add(new JLabel("Trang"), g);
        g.gridx = 3; g.fill = GridBagConstraints.NONE; card.add(page, g);

        g.gridy = 4; g.gridx = 0; g.fill = GridBagConstraints.HORIZONTAL; card.add(new JLabel("Thứ tự"), g);
        g.gridx = 1; g.fill = GridBagConstraints.NONE; card.add(order, g);
        g.gridx = 2; g.gridwidth = 2; g.fill = GridBagConstraints.HORIZONTAL; card.add(active, g);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        freshBtn.addActionListener(e -> {
            questionTable.clearSelection();
            clearForm();
        });
        hideBtn.addActionListener(e -> hideQuestion());
        saveBtn.addActionListener(e -> save());
        buttons.add(freshBtn);
        buttons.add(hideBtn);
        buttons.add(saveBtn);
        g.gridy = 5; g.gridx = 0; g.gridwidth = 4; card.add(buttons, g);
        return card;
    }

    private void clearForm() {
        editingId = null;
        formTitle.setText("Thêm câu hỏi vào chủ đề đang chọn");
        content.setText("");
        answer.setText("");
        page.setValue(1);
        order.setValue(0);
        active.setSelected(true);
        hideBtn.setEnabled(false);
    }

    private void fillForm(Question q) {
        editingId = q.id();
        formTitle.setText("Sửa câu hỏi");
        content.setText(q.content());
        answer.setText(q.answer());
        page.setValue(q.page());
        order.setValue(q.sortOrder());
        active.setSelected(q.active());
        hideBtn.setEnabled(true);
        for (int i = 0; i < document.getItemCount(); i++) {
            if (document.getItemAt(i).id().equals(q.documentId())) document.setSelectedIndex(i);
        }
    }

    private void save() {
        Topic t = topicList.getSelectedValue();
        Document d = (Document) document.getSelectedItem();
        if (t == null) { reportValidation("question.topic.required"); Ui.info(this, "Chọn chủ đề trước."); return; }
        if (d == null) { reportValidation("question.source.required"); Ui.info(this, "Mỗi câu trả lời phải có tài liệu nguồn — tải tài liệu lên trước."); return; }
        String c = content.getText().trim();
        String a = answer.getText().trim();
        if (c.isEmpty() || a.isEmpty()) {
            reportValidation(c.isEmpty() ? "question.content.required" : "question.answer.required");
            Ui.info(this, "Nhập đầy đủ nội dung câu hỏi và câu trả lời.");
            return;
        }
        int pg = (Integer) page.getValue();
        int so = (Integer) order.getValue();
        boolean on = active.isSelected();
        UUID id = editingId;
        saveBtn.setEnabled(false);
        Async.run(this, () -> id == null
                ? questions.create(t.id(), c, a, d.id(), pg, so, on)
                : questions.update(id, c, a, d.id(), pg, so, on), q -> {
            saveBtn.setEnabled(true);
            Ui.info(this, "Đã lưu câu hỏi.");
            reloadTopics(t.id());
        }, err -> {
            saveBtn.setEnabled(true);
            Async.showError(this, err);
        });
    }

    private void reportValidation(String reason) {
        Async.run(this, () -> { questions.reportValidation(reason); return null; }, ignored -> {}, ignored -> {});
    }

    private void hideQuestion() {
        if (editingId == null) { Ui.info(this, "Chọn một câu hỏi trong bảng trước."); return; }
        UUID id = editingId;
        Async.run(this, () -> {
            questions.hide(id);
            return null;
        }, x -> reloadQuestions());
    }

    private static final class QuestionTable extends AbstractTableModel {
        private static final String[] COLS = {"Câu hỏi", "Tài liệu nguồn", "Trang", "Hiển thị"};
        private List<Question> rows = new ArrayList<>();

        void set(List<Question> rows) {
            this.rows = rows;
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int c) { return COLS[c]; }

        @Override
        public Object getValueAt(int r, int c) {
            Question q = rows.get(r);
            return switch (c) {
                case 0 -> q.content();
                case 1 -> q.documentTitle();
                case 2 -> q.page();
                default -> q.active() ? "Có" : "Đã ẩn";
            };
        }
    }
}
