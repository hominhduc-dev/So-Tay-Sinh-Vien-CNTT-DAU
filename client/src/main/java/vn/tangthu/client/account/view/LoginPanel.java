package vn.tangthu.client.account.view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import vn.tangthu.client.account.controller.AuthController;
import vn.tangthu.client.account.model.Session;
import vn.tangthu.client.common.net.SocketClient;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Ui;

/** UC01 — màn đăng nhập. Nhập luôn địa chỉ máy chủ để chạy được trong LAN. */
public class LoginPanel extends JPanel {
    private final JTextField host = new JTextField(14);
    private final JTextField port = new JTextField(5);
    private final JTextField login = new JTextField(20);
    private final JPasswordField password = new JPasswordField(20);
    private final JLabel status = new JLabel(" ");
    private final JButton submit = Ui.primaryButton("Đăng nhập");

    public LoginPanel(String defaultHost, int defaultPort, Consumer<Session> onLoggedIn) {
        super(new GridBagLayout());
        setBackground(Ui.BG_APP);

        host.setText(defaultHost);
        port.setText(String.valueOf(defaultPort));
        status.setForeground(Ui.DANGER_FG);
        status.setHorizontalAlignment(SwingConstants.CENTER);

        Ui.placeholder(login, "Nhập mã SV hoặc email (VD: SV001)");
        Ui.placeholder(password, "Nhập mật khẩu");
        Ui.enableReveal(password);
        Ui.placeholder(host, "localhost hoặc IP LAN");

        login.setPreferredSize(new Dimension(350, 34));
        password.setPreferredSize(new Dimension(350, 34));
        host.setPreferredSize(new Dimension(260, 34));
        port.setPreferredSize(new Dimension(76, 34));
        submit.setPreferredSize(new Dimension(350, 38));

        JPanel card = Ui.card(new GridBagLayout(), 32);
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.HORIZONTAL;
        g.gridx = 0;
        g.gridy = 0;
        g.weightx = 1;

        JPanel badgeWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        badgeWrap.setOpaque(false);
        badgeWrap.add(Ui.badge("ĐH KIẾN TRÚC ĐÀ NẴNG · KHOA CNTT", Ui.PRIMARY_SOFT, Ui.PRIMARY));
        g.insets = new Insets(0, 0, 10, 0);
        card.add(badgeWrap, g);

        g.gridy++;
        g.insets = new Insets(0, 0, 4, 0);
        JLabel t = Ui.title("Sổ Tay Sinh Viên CNTT");
        t.setForeground(Ui.PRIMARY);
        t.setHorizontalAlignment(SwingConstants.CENTER);
        card.add(t, g);

        g.gridy++;
        g.insets = new Insets(0, 0, 18, 0);
        JLabel sub = new JLabel("Tra cứu quy định học vụ", SwingConstants.CENTER);
        sub.setForeground(Ui.TEXT_MUTED);
        sub.setFont(sub.getFont().deriveFont(Font.PLAIN));
        card.add(sub, g);

        addField(card, g, "Mã SV / email", login);
        addField(card, g, "Mật khẩu", password);

        JPanel server = new JPanel(new BorderLayout(8, 0));
        server.setOpaque(false);
        server.add(host, BorderLayout.CENTER);
        JPanel portWrap = new JPanel(new BorderLayout(6, 0));
        portWrap.setOpaque(false);
        portWrap.add(Ui.mutedLabel(":"), BorderLayout.WEST);
        portWrap.add(port, BorderLayout.CENTER);
        server.add(portWrap, BorderLayout.EAST);
        addField(card, g, "Máy chủ (IP : cổng)", server);

        g.gridy++;
        g.insets = new Insets(12, 0, 6, 0);
        card.add(submit, g);

        g.gridy++;
        g.insets = new Insets(2, 0, 0, 0);
        card.add(status, g);
        add(card);

        submit.addActionListener(e -> submit(onLoggedIn));
        password.addActionListener(e -> submit(onLoggedIn));
        login.addActionListener(e -> password.requestFocusInWindow());
    }

    private static void addField(JPanel p, GridBagConstraints g, String label, java.awt.Component field) {
        g.gridy++;
        g.insets = new Insets(4, 0, 4, 0);
        JLabel lbl = new JLabel(label);
        lbl.setFont(lbl.getFont().deriveFont(Font.BOLD));
        lbl.setForeground(Ui.TEXT_PRIMARY);
        p.add(lbl, g);

        g.gridy++;
        g.insets = new Insets(0, 0, 8, 0);
        p.add(field, g);
    }

    private void setInputsEnabled(boolean enabled) {
        submit.setEnabled(enabled);
        login.setEnabled(enabled);
        password.setEnabled(enabled);
        host.setEnabled(enabled);
        port.setEnabled(enabled);
    }

    private void submit(Consumer<Session> onLoggedIn) {
        String user = login.getText().trim();
        String pass = new String(password.getPassword());
        if (user.isEmpty() || pass.isEmpty()) {
            status.setForeground(Ui.DANGER_FG);
            status.setText("Nhập tên đăng nhập và mật khẩu.");
            return;
        }
        int p;
        try {
            p = Integer.parseInt(port.getText().trim());
        } catch (NumberFormatException ex) {
            status.setForeground(Ui.DANGER_FG);
            status.setText("Cổng phải là số.");
            return;
        }
        String h = host.getText().trim();
        setInputsEnabled(false);
        status.setForeground(Ui.TEXT_MUTED);
        status.setText("Đang kết nối " + h + ":" + p + " …");
        Async.run(this, () -> {
            SocketClient client = new SocketClient(h, p);
            try {
                return new Session(client, new AuthController(client).login(user, pass).user());
            } catch (RuntimeException e) {
                client.close();
                throw e;
            }
        }, session -> {
            setInputsEnabled(true);
            status.setText(" ");
            password.setText("");
            onLoggedIn.accept(session);
        }, err -> {
            setInputsEnabled(true);
            status.setForeground(Ui.DANGER_FG);
            status.setText(err.getMessage());
        });
    }

    public void focusLogin() {
        login.requestFocusInWindow();
    }
}
