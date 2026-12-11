package vn.tangthu.client.admin.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import vn.tangthu.client.account.model.Role;
import vn.tangthu.client.account.model.User;
import vn.tangthu.client.admin.controller.AdminController;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;

/** UC14 tra cứu, UC15 khóa / mở, UC16 phân quyền. Quản trị viên không tự khóa / tự hạ vai (server chặn). */
public class UsersPanel extends JPanel implements Refreshable {
    private static final int SIZE = 20;
    private final AdminController admin;
    private final UserTable model = new UserTable();
    private final JTable table = new JTable(model);
    private final JTextField search = Ui.placeholder(new JTextField(22), "Tìm mã, email hoặc họ tên…");
    private final JComboBox<Role> role = new JComboBox<>(Role.values());
    private final JButton toggle = Ui.dangerButton("Khóa tài khoản");
    private final JButton apply = Ui.primaryButton("Áp dụng");
    private final JButton prev = Ui.subtleButton("‹ Trước");
    private final JButton next = Ui.subtleButton("Sau ›");
    private final JLabel pageLabel = Ui.mutedLabel("");
    private boolean updatingSelection;
    private int page;
    private int totalPages = 1;

    public UsersPanel(AdminController admin) {
        super(new BorderLayout(0, 12));
        this.admin = admin;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 12);

        JPanel card = Ui.card(new BorderLayout(0, 10), 14);

        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setOpaque(false);

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        search.setPreferredSize(new Dimension(260, 32));
        JButton find = Ui.subtleButton("Tìm");
        left.add(search);
        left.add(find);
        bar.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        role.setPreferredSize(new Dimension(150, 32));
        right.add(toggle);
        right.add(Ui.mutedLabel("Vai"));
        right.add(role);
        right.add(apply);
        bar.add(right, BorderLayout.EAST);
        card.add(bar, BorderLayout.NORTH);

        find.addActionListener(e -> load(0));
        search.addActionListener(e -> load(0));
        toggle.addActionListener(e -> toggle());
        apply.addActionListener(e -> changeRole());
        role.addActionListener(e -> {
            if (!updatingSelection) updateApplyButton();
        });

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Ui.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setPreferredWidth(200);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setPreferredWidth(90);
        table.getColumnModel().getColumn(5).setPreferredWidth(130);
        table.getColumnModel().getColumn(5).setCellRenderer(Ui.statusCellRenderer(
                v -> "Đang hoạt động".equals(v) ? Ui.SUCCESS_FG : Ui.DANGER_FG));

        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            User u = selectedOrNull();
            updatingSelection = true;
            if (u != null) role.setSelectedItem(u.role());
            updatingSelection = false;
            updateButtons();
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0xE2E8F0)));
        card.add(scroll, BorderLayout.CENTER);

        JPanel paging = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        paging.setOpaque(false);
        prev.addActionListener(e -> { if (page > 0) load(page - 1); });
        next.addActionListener(e -> { if (page + 1 < totalPages) load(page + 1); });
        paging.add(prev);
        paging.add(pageLabel);
        paging.add(next);
        card.add(paging, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
        updateButtons();
        load(0);
    }

    @Override
    public void refreshOnShow() {
        load(page);
    }

    private void load(int p) {
        String q = search.getText().trim();
        Async.run(this, () -> admin.users(q.isEmpty() ? null : q, p, SIZE), r -> {
            page = r.page();
            totalPages = Math.max(1, r.totalPages());
            model.set(r.items());
            pageLabel.setText("Trang " + (page + 1) + " / " + totalPages + " · " + r.total() + " tài khoản");
            updateButtons();
        });
    }

    private void updateButtons() {
        User u = selectedOrNull();
        boolean hasRow = u != null;
        toggle.setEnabled(hasRow);
        role.setEnabled(hasRow);
        if (u != null) {
            if (u.active()) {
                toggle.setText("Khóa tài khoản");
                Ui.applyDangerStyle(toggle);
            } else {
                toggle.setText("Mở khóa");
                Ui.applySubtleStyle(toggle);
            }
        } else {
            toggle.setText("Khóa tài khoản");
            Ui.applyDangerStyle(toggle);
        }
        updateApplyButton();
        prev.setEnabled(page > 0);
        next.setEnabled(page + 1 < totalPages);
    }

    private void updateApplyButton() {
        User u = selectedOrNull();
        Role selectedRole = (Role) role.getSelectedItem();
        apply.setEnabled(u != null && selectedRole != null && selectedRole != u.role());
    }

    private User selectedOrNull() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.rows.get(table.convertRowIndexToModel(row));
    }

    private User selected() {
        User u = selectedOrNull();
        if (u == null) Ui.info(this, "Chọn một tài khoản trong bảng trước.");
        return u;
    }

    private void toggle() {
        User u = selected();
        if (u == null) return;
        String verb = u.active() ? "Khóa" : "Mở khóa";
        if (!Ui.confirm(this, verb + " tài khoản " + u.code() + " — " + u.fullName() + "?")) return;
        Async.run(this, () -> admin.setActive(u.id(), !u.active()), x -> load(page));
    }

    private void changeRole() {
        User u = selected();
        Role r = (Role) role.getSelectedItem();
        if (u == null || r == null || r == u.role()) return;
        Async.run(this, () -> admin.setRole(u.id(), r), x -> load(page));
    }

    private static final class UserTable extends AbstractTableModel {
        private static final String[] COLS = {"Mã", "Họ tên", "Email", "Vai", "Khoa", "Trạng thái"};
        private List<User> rows = new ArrayList<>();

        void set(List<User> rows) {
            this.rows = rows;
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int c) { return COLS[c]; }

        @Override
        public Object getValueAt(int r, int c) {
            User u = rows.get(r);
            return switch (c) {
                case 0 -> u.code();
                case 1 -> u.fullName();
                case 2 -> u.email();
                case 3 -> u.role();
                case 4 -> u.department();
                default -> u.active() ? "Đang hoạt động" : "Đã khóa";
            };
        }
    }
}
