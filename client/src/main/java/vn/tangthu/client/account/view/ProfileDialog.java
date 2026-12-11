package vn.tangthu.client.account.view;

import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import vn.tangthu.client.account.controller.AuthController;
import vn.tangthu.client.account.model.User;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Ui;

/** UC03 — xem thông tin cá nhân: gửi {@code auth.me}, hiện hồ sơ server trả về (luôn là dữ liệu mới nhất trong CSDL). */
public final class ProfileDialog {
    private ProfileDialog() {}

    public static void show(Window owner, AuthController auth) {
        Async.run(owner, auth::me, (User u) -> {
            JPanel p = Ui.pad(new JPanel(new GridBagLayout()), 8);
            GridBagConstraints g = new GridBagConstraints();
            g.insets = new Insets(6, 4, 6, 16);
            g.anchor = GridBagConstraints.WEST;

            row(p, g, "Mã", valueLabel(u.code()));
            row(p, g, "Họ tên", valueLabel(u.fullName()));
            row(p, g, "Email", valueLabel(u.email()));
            row(p, g, "Vai", Ui.badge(u.role().toString(), Ui.PRIMARY_SOFT, Ui.PRIMARY));
            row(p, g, "Khoa", valueLabel(u.department()));
            row(p, g, "Trạng thái", u.active()
                    ? Ui.badge("Đang hoạt động", Ui.SUCCESS_BG, Ui.SUCCESS_FG)
                    : Ui.badge("Đã khóa", Ui.DANGER_BG, Ui.DANGER_FG));
            JOptionPane.showMessageDialog(owner, p, "Thông tin cá nhân", JOptionPane.PLAIN_MESSAGE);
        });
    }

    private static JLabel valueLabel(String value) {
        JLabel l = new JLabel(value == null ? "—" : value);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        l.setForeground(Ui.TEXT_PRIMARY);
        return l;
    }

    private static void row(JPanel p, GridBagConstraints g, String label, JComponent value) {
        g.gridy++;
        g.gridx = 0;
        g.weightx = 0;
        p.add(Ui.mutedLabel(label), g);
        g.gridx = 1;
        g.weightx = 1;
        p.add(value, g);
    }
}
