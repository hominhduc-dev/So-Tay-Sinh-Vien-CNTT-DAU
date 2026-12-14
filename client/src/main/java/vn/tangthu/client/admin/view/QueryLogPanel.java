package vn.tangthu.client.admin.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import vn.tangthu.client.admin.controller.AdminController;
import vn.tangthu.client.admin.model.QueryLogEntry;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;

/** Lịch sử thao tác cơ sở dữ liệu phát sinh từ các action thực tế của ứng dụng. */
public class QueryLogPanel extends JPanel implements Refreshable {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final AdminController admin;
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Thời điểm", "Action", "Thao tác", "Bảng", "Kết quả", "Thời gian (ms)"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JButton refresh = Ui.primaryButton("Làm mới");
    private final JLabel status = Ui.mutedLabel("Tự cập nhật mỗi 3 giây · lưu tối đa 500 bản ghi gần nhất trong bộ nhớ server");
    private boolean loading;

    public QueryLogPanel(AdminController admin) {
        super(new BorderLayout(0, 14));
        this.admin = admin;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 20);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel title = new JPanel(new BorderLayout(0, 4));
        title.setOpaque(false);
        title.add(Ui.title("Giám sát cơ sở dữ liệu"), BorderLayout.NORTH);
        title.add(Ui.mutedLabel("Lịch sử truy vấn thực tế được kích hoạt qua các thao tác trong ứng dụng"), BorderLayout.SOUTH);
        header.add(title, BorderLayout.WEST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        refresh.addActionListener(e -> load());
        actions.add(refresh);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JTable table = new JTable(model);
        table.setRowHeight(30);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(145);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(250);
        table.getColumnModel().getColumn(3).setPreferredWidth(260);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    @Override public void refreshOnShow() { load(); }

    private void load() {
        if (loading) return;
        loading = true;
        refresh.setEnabled(false);
        Async.run(this, () -> admin.queryLog(200), this::showEntries, error -> {
            loading = false;
            refresh.setEnabled(true);
            status.setText("Không tải được lịch sử: " + error.getMessage());
        });
    }

    private void showEntries(List<QueryLogEntry> entries) {
        loading = false;
        refresh.setEnabled(true);
        model.setRowCount(0);
        for (QueryLogEntry entry : entries) {
            model.addRow(new Object[] {TIME.format(entry.time()), entry.action(), entry.operation(), entry.tables(),
                    entry.outcome(), String.format("%.2f", entry.durationMs())});
        }
        status.setText("Hiển thị " + entries.size() + " bản ghi gần nhất · cập nhật " + TIME.format(Instant.now()));
    }
}
