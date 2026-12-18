package vn.tangthu.client.content.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.AbstractTableModel;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;
import vn.tangthu.client.content.controller.RagGapController;
import vn.tangthu.client.content.controller.RagGapController.Gap;
import vn.tangthu.client.content.controller.RagGapController.Report;

public class RagGapsPanel extends JPanel implements Refreshable {
    public static final String TITLE = "Câu hỏi chưa có nguồn";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final RagGapController gaps;
    private final JTextField from = Ui.placeholder(new JTextField(10), "YYYY-MM-DD");
    private final JTextField until = Ui.placeholder(new JTextField(10), "YYYY-MM-DD");
    private final JSpinner threshold = new JSpinner(new SpinnerNumberModel(3, 1, 100, 1));
    private final JButton save = Ui.primaryButton("Lưu đợt tốt nghiệp");
    private final JButton refresh = Ui.subtleButton("Làm mới");
    private final JLabel info = Ui.mutedLabel("Đang chờ tải báo cáo…");
    private final JTabbedPane reports = new JTabbedPane();
    private final JLabel priorityInfo = Ui.mutedLabel("");
    private final GapTableModel weekly = new GapTableModel();
    private final GapTableModel early = new GapTableModel();
    private boolean busy;
    private boolean loaded;

    public RagGapsPanel(RagGapController gaps) {
        super(new BorderLayout(0, 12));
        this.gaps = gaps;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 12);
        var card = Ui.card(new BorderLayout(0, 9), 14);
        add(card, BorderLayout.CENTER);

        JPanel header = new JPanel(new BorderLayout(0, 8));
        header.setOpaque(false);
        header.add(Ui.sectionTitle(TITLE), BorderLayout.NORTH);
        header.add(Ui.mutedLabel("Các câu AI chưa đủ căn cứ được gom thành nhóm; chỉ hiện số lượng, không hiện sinh viên hay câu hỏi gốc."),
                BorderLayout.CENTER);
        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        form.setOpaque(false);
        form.add(new JLabel("Từ"));
        form.add(from);
        form.add(new JLabel("đến"));
        form.add(until);
        from.getAccessibleContext().setAccessibleName("Ngày bắt đầu đợt tốt nghiệp");
        until.getAccessibleContext().setAccessibleName("Ngày kết thúc đợt tốt nghiệp");
        form.add(new JLabel("Số sinh viên để báo sớm"));
        form.add(threshold);
        form.add(save);
        form.add(refresh);
        header.add(form, BorderLayout.SOUTH);
        card.add(header, BorderLayout.NORTH);
        card.add(reports, BorderLayout.CENTER);

        reports.addTab("Tổng hợp tuần", tablePanel(weekly,
                Ui.mutedLabel("Bản tổng hợp tuần mới hiện từ thứ Bảy và cập nhật đến hết Chủ nhật (giờ Việt Nam).")));
        reports.addTab("Báo sớm tốt nghiệp", tablePanel(early, priorityInfo));
        card.add(info, BorderLayout.SOUTH);
        save.addActionListener(e -> save());
        refresh.addActionListener(e -> refreshOnShow());
        save.setEnabled(false);
    }

    private JPanel tablePanel(GapTableModel model, JLabel meta) {
        JPanel p = Ui.card(new BorderLayout(0, 8), 10);
        p.add(meta, BorderLayout.NORTH);
        JTable table = new JTable(model);
        Ui.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(340);
        table.setAutoCreateRowSorter(true);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    @Override
    public void refreshOnShow() {
        if (busy) return;
        working(true);
        Async.run(this, gaps::report, this::apply, this::showError);
    }

    private void save() {
        if (busy || !loaded) return;
        String begin = from.getText().strip(), end = until.getText().strip();
        try {
            threshold.commitEdit();
        } catch (java.text.ParseException ex) {
            Ui.info(this, "Ngưỡng phải là số nguyên từ 1 đến 100.");
            return;
        }
        int limit = (Integer) threshold.getValue();
        working(true);
        Async.run(this, () -> {
            gaps.configure(begin, end, limit);
            return gaps.report();
        }, this::apply, this::showError);
    }

    private void working(boolean value) {
        busy = value;
        refresh.setEnabled(!value);
        save.setEnabled(loaded && !value);
        from.setEnabled(!value);
        until.setEnabled(!value);
        threshold.setEnabled(!value);
    }

    private void apply(Report report) {
        boolean first = !loaded;
        loaded = true;
        working(false);
        from.setText(report.settings().from() == null ? "" : report.settings().from().toString());
        until.setText(report.settings().until() == null ? "" : report.settings().until().toString());
        threshold.setValue(report.settings().alertStudents());
        weekly.set(report.weekly());
        early.set(report.early());
        var weekSpan = report.weekFrom().format(DATE) + " – " + report.weekUntil().format(DATE);
        reports.setTitleAt(0, "Tổng hợp tuần · " + weekSpan);
        reports.setTitleAt(1, "Báo sớm tốt nghiệp (" + report.early().size() + ")");
        priorityInfo.setText(report.seasonActive()
                ? "Đang theo dõi đợt tốt nghiệp. Mỗi nhóm vượt ngưỡng chỉ hiện một dòng."
                : "Chưa trong đợt tốt nghiệp. Đặt khoảng ngày ở trên để bật báo sớm.");
        info.setText(report.weekly().isEmpty() && report.early().isEmpty()
                ? "Chưa có nhóm câu hỏi trong các khoảng đang xem."
                : "Gợi ý: bổ sung PDF phù hợp trong tab Tài liệu, rồi chọn Lập chỉ mục AI.");
        if (first && !report.early().isEmpty()) reports.setSelectedIndex(1);
    }

    private void showError(vn.tangthu.client.common.net.ApiError err) {
        working(false);
        info.setText(err.getMessage());
        if (err.isAuthFailure()) Async.showError(this, err);
    }

    private static final class GapTableModel extends AbstractTableModel {
        private List<Gap> rows = List.of();
        private static final String[] COLS = {"Chủ đề", "Sinh viên khác nhau", "Lượt hỏi", "Mã nhóm"};

        void set(List<Gap> items) {
            rows = List.copyOf(items);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int column) { return COLS[column]; }
        @Override public Class<?> getColumnClass(int column) { return column == 1 || column == 2 ? Long.class : String.class; }

        @Override public Object getValueAt(int row, int col) {
            Gap gap = rows.get(row);
            return switch (col) {
                case 0 -> gap.topic();
                case 1 -> gap.students();
                case 2 -> gap.attempts();
                case 3 -> gap.id().toString().substring(0, 8);
                default -> "";
            };
        }
    }
}
