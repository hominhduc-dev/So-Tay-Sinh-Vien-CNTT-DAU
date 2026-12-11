package vn.tangthu.client.account.view;

import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import vn.tangthu.client.account.controller.AuthController;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Ui;

/** UC04 — đổi mật khẩu. */
public final class ChangePasswordDialog {
    private ChangePasswordDialog() {}

    public static void show(Window owner, AuthController auth) {
        JPasswordField current = Ui.enableReveal(Ui.placeholder(new JPasswordField(20), "Nhập mật khẩu hiện tại"));
        JPasswordField next = Ui.enableReveal(Ui.placeholder(new JPasswordField(20), "Tối thiểu 8 ký tự"));
        JPasswordField again = Ui.enableReveal(Ui.placeholder(new JPasswordField(20), "Nhập lại mật khẩu mới"));
        Dimension fieldSize = new Dimension(240, 32);
        current.setPreferredSize(fieldSize);
        next.setPreferredSize(fieldSize);
        again.setPreferredSize(fieldSize);

        JPanel p = Ui.pad(new JPanel(new GridBagLayout()), 8);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 4, 6, 12);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;

        row(p, g, "Mật khẩu hiện tại", current);
        row(p, g, "Mật khẩu mới (≥ 8 ký tự)", next);
        row(p, g, "Nhập lại mật khẩu mới", again);

        int ok = JOptionPane.showConfirmDialog(owner, p, "Đổi mật khẩu", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) return;
        String n = new String(next.getPassword());
        if (!n.equals(new String(again.getPassword()))) {
            Ui.error(owner, "Hai lần nhập mật khẩu mới không khớp.");
            return;
        }
        String c = new String(current.getPassword());
        Async.run(owner, () -> {
            auth.changePassword(c, n);
            return null;
        }, v -> Ui.info(owner, "Đã đổi mật khẩu."));
    }

    private static void row(JPanel p, GridBagConstraints g, String label, JPasswordField field) {
        g.gridy++;
        g.gridx = 0;
        g.weightx = 0;
        p.add(new JLabel(label), g);
        g.gridx = 1;
        g.weightx = 1;
        p.add(field, g);
    }
}
