package vn.tangthu.client.admin.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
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
import vn.tangthu.client.admin.model.SystemErrorEntry;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;

/** Lịch sử lỗi xử lý yêu cầu trên server, chỉ hiển thị cho SYSTEM_ADMIN. */
public class SystemErrorsPanel extends JPanel implements Refreshable {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final AdminController admin;
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Thời điểm", "IP peer", "Nhóm", "Action", "Mã lỗi", "Thông báo"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JButton refresh = Ui.primaryButton("Làm mới");
    private final JLabel status = Ui.mutedLabel("Nhấn Làm mới để tải · lưu tối đa 300 sự kiện gần nhất trong bộ nhớ server");
    private boolean loading;

    public SystemErrorsPanel(AdminController admin) {
        super(new BorderLayout(0, 14));
        this.admin = admin;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 20);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel title = new JPanel(new BorderLayout(0, 4));
        title.setOpaque(false);
        title.add(Ui.title("Giám sát lỗi"), BorderLayout.NORTH);
        title.add(Ui.mutedLabel("Lỗi chức năng, kết nối TCP và cơ sở dữ liệu do server ghi nhận"), BorderLayout.SOUTH);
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
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    @Override public void refreshOnShow() { load(); }

    private void load() {
        if (loading) return;
        loading = true;
        refresh.setEnabled(false);
        Async.run(this, () -> admin.systemErrors(200), this::showEntries, error -> {
            loading = false;
            refresh.setEnabled(true);
            status.setText("Không tải được lỗi: " + error.getMessage());
        });
    }

    private void showEntries(List<SystemErrorEntry> entries) {
        loading = false;
        refresh.setEnabled(true);
        model.setRowCount(0);
        for (SystemErrorEntry entry : entries) {
            model.addRow(new Object[] {TIME.format(entry.time()), entry.clientIp(), entry.category(), entry.action(), entry.code(), entry.message()});
        }
        status.setText(entries.isEmpty() ? "Chưa ghi nhận lỗi nào." : "Đang hiển thị " + entries.size() + " lỗi gần nhất.");
    }
}
