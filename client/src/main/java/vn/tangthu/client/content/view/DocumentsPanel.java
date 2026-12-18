package vn.tangthu.client.content.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import vn.tangthu.client.content.model.RagIndexJob;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import vn.tangthu.client.common.net.PageResult;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.FileOpener;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;
import vn.tangthu.client.content.controller.DocumentController;
import vn.tangthu.client.content.model.Document;

/** Kho tài liệu. Sinh viên: tìm và mở. Giáo vụ: thêm tải lên (UC10), đổi tên (UC11), gỡ (UC12). */
public class DocumentsPanel extends JPanel implements Refreshable {
    private static final int SIZE = 20;
    private final DocumentController documents;
    private final DocumentTable model = new DocumentTable();
    private final JTable table = new JTable(model);
    private final JTextField search = Ui.placeholder(new JTextField(24), "Tìm theo tiêu đề tài liệu…");
    private final JLabel pageLabel = Ui.mutedLabel("");
    private final JButton open = Ui.subtleButton("Mở tài liệu");
    private final JButton rename = Ui.subtleButton("Đổi tên…");
    private final JButton remove = Ui.dangerButton("Gỡ");
    private final JButton prev = Ui.subtleButton("‹ Trước");
    private final JButton next = Ui.subtleButton("Sau ›");
    private final JButton indexPdf = Ui.subtleButton("Lập chỉ mục AI");
    private final JLabel indexStatus = Ui.mutedLabel("");
    private boolean indexing;
    private final boolean canEdit;
    private int page;
    private int totalPages = 1;

    public DocumentsPanel(DocumentController documents, boolean canEdit) {
        super(new BorderLayout(0, 12));
        this.documents = documents;
        this.canEdit = canEdit;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 12);

        JPanel card = Ui.card(new BorderLayout(0, 10), 14);

        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setOpaque(false);

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        search.setPreferredSize(new Dimension(280, 32));
        JButton find = Ui.subtleButton("Tìm");
        left.add(search);
        left.add(find);
        bar.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(open);
        if (canEdit) {
            JButton upload = Ui.primaryButton("Tải lên…");
            upload.addActionListener(e -> upload());
            rename.addActionListener(e -> rename());
            remove.addActionListener(e -> remove());
            indexPdf.addActionListener(e -> indexSelected());
            right.add(indexPdf);
            right.add(upload);
            right.add(rename);
            right.add(remove);
        }
        bar.add(right, BorderLayout.EAST);
        card.add(bar, BorderLayout.NORTH);

        find.addActionListener(e -> load(0));
        search.addActionListener(e -> load(0));
        open.addActionListener(e -> openSelected());

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Ui.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(420);
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(2).setPreferredWidth(90);
        table.getColumnModel().getColumn(3).setPreferredWidth(180);
        table.getColumnModel().getColumn(4).setPreferredWidth(150);

        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.getColumnModel().getColumn(1).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updateButtons();
        });
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0xE2E8F0)));
        card.add(scroll, BorderLayout.CENTER);

        JPanel paging = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        paging.setOpaque(false);
        prev.addActionListener(e -> { if (page > 0) load(page - 1); });
        next.addActionListener(e -> { if (page + 1 < totalPages) load(page + 1); });
        paging.add(indexStatus);
        paging.add(prev);
        paging.add(pageLabel);
        paging.add(next);
        card.add(paging, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
        updateButtons();
    }

    @Override
    public void refreshOnShow() {
        load(page);
    }

    private void load(int p) {
        String q = search.getText().trim();
        Async.run(this, () -> documents.list(q.isEmpty() ? null : q, p, SIZE), (PageResult<Document> r) -> {
            page = r.page();
            totalPages = Math.max(1, r.totalPages());
            model.set(r.items());
            pageLabel.setText("Trang " + (page + 1) + " / " + totalPages + " · " + r.total() + " tài liệu");
            updateButtons();
        });
    }

    private void updateButtons() {
        boolean hasRow = table.getSelectedRow() >= 0;
        open.setEnabled(hasRow);
        if (canEdit) {
            int row = table.getSelectedRow();
            indexPdf.setEnabled(!indexing && row >= 0
                    && "application/pdf".equals(model.rows.get(table.convertRowIndexToModel(row)).mimeType()));
            rename.setEnabled(hasRow);
            remove.setEnabled(hasRow);
        }
        prev.setEnabled(page > 0);
        next.setEnabled(page + 1 < totalPages);
    }

    private Document selected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            Ui.info(this, "Chọn một tài liệu trong bảng trước.");
            return null;
        }
        return model.rows.get(table.convertRowIndexToModel(row));
    }

    private void indexSelected() {
        Document d = selected();
        if (d == null || indexing) return;
        if (!Ui.confirm(this, "Cho phép trợ lý AI tra cứu PDF này? Chỉ chọn tài liệu dùng chung cho sinh viên.")) return;
        indexing = true;
        indexStatus.setText("Đang gửi…");
        updateButtons();
        Async.run(this, () -> documents.indexPdf(d.id()), this::pollIndex, this::indexError);
    }

    private void pollIndex(RagIndexJob job) {
        indexStatus.setText(job.message());
        if ("QUEUED".equals(job.status()) || "RUNNING".equals(job.status())) {
            Timer next = new Timer(1500, e ->
                    Async.run(this, () -> documents.indexStatus(job.id()), this::pollIndex, this::indexError));
            next.setRepeats(false);
            next.start();
        } else {
            indexing = false;
            updateButtons();
        }
    }

    private void indexError(vn.tangthu.client.common.net.ApiError error) {
        indexing = false;
        indexStatus.setText("Không lập được chỉ mục.");
        updateButtons();
        Async.showError(this, error);
    }

    private void openSelected() {
        Document d = selected();
        if (d != null) Async.run(this, () -> documents.download(d.id()), f -> FileOpener.open(this, f, null));
    }

    private void upload() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("PDF hoặc Word (*.pdf, *.docx)", "pdf", "docx"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path file = fc.getSelectedFile().toPath();
        String name = file.getFileName().toString();
        String title = JOptionPane.showInputDialog(this, "Tiêu đề tài liệu (3–500 ký tự)",
                name.replaceFirst("\\.[^.]+$", ""));
        if (title == null) return;
        Async.run(this, () -> documents.upload(title.trim(), file), d -> {
            Ui.info(this, "Đã tải lên \"" + d.title() + "\"" + (d.pageCount() == null ? "." : " — " + d.pageCount() + " trang."));
            load(0);
        });
    }

    private void rename() {
        Document d = selected();
        if (d == null) return;
        String title = JOptionPane.showInputDialog(this, "Tiêu đề mới", d.title());
        if (title == null || title.isBlank()) return;
        Async.run(this, () -> documents.rename(d.id(), title.trim()), x -> load(page));
    }

    private void remove() {
        Document d = selected();
        if (d == null || !Ui.confirm(this, "Gỡ tài liệu \"" + d.title() + "\"?")) return;
        Async.run(this, () -> {
            documents.delete(d.id());
            return null;
        }, x -> load(page));
    }

    private static final class DocumentTable extends AbstractTableModel {
        private static final String[] COLS = {"Tiêu đề", "Loại", "Số trang", "Người tải lên", "Ngày tải"};
        private List<Document> rows = new ArrayList<>();

        void set(List<Document> rows) {
            this.rows = rows;
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int c) { return COLS[c]; }

        @Override
        public Object getValueAt(int r, int c) {
            Document d = rows.get(r);
            return switch (c) {
                case 0 -> d.title();
                case 1 -> d.kind();
                case 2 -> d.pageCount() == null ? "—" : d.pageCount();
                case 3 -> d.uploadedBy();
                default -> Ui.date(d.createdAt());
            };
        }
    }
}
