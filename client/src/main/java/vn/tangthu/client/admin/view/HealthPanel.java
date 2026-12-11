package vn.tangthu.client.admin.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.Duration;
import java.time.Instant;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import vn.tangthu.client.admin.controller.AdminController;
import vn.tangthu.client.admin.model.Health;
import vn.tangthu.client.common.view.Async;
import vn.tangthu.client.common.view.Refreshable;
import vn.tangthu.client.common.view.Ui;

/** UC20 — trạng thái hệ thống, kèm đo độ trễ khứ hồi của kết nối TCP. */
public class HealthPanel extends JPanel implements Refreshable {
    private static final Color NEUTRAL_BG = new Color(0xEEF2F6);

    private final AdminController admin;
    private final JLabel statusBadge = Ui.badge("Đang kiểm tra…", NEUTRAL_BG, Ui.TEXT_MUTED);
    private final JLabel dbBadge = Ui.badge("—", NEUTRAL_BG, Ui.TEXT_MUTED);
    private final JLabel latencyValue = metricLabel("—");
    private final JLabel uptimeValue = metricLabel("—");

    private final JLabel server = detailValue("—");
    private final JLabel protocol = detailValue("TCP, khung 4 byte độ dài (big-endian) + JSON UTF-8");
    private final JLabel time = detailValue("—");
    private final JLabel lastChecked = detailValue("—");
    private final JButton check = Ui.primaryButton("Kiểm tra lại");

    public HealthPanel(AdminController admin, String address) {
        super(new BorderLayout());
        this.admin = admin;
        setBackground(Ui.BG_APP);
        Ui.pad(this, 20);
        server.setText(address);

        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setOpaque(false);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel titleBox = new JPanel(new BorderLayout(0, 4));
        titleBox.setOpaque(false);
        titleBox.add(Ui.title("Trạng thái hệ thống"), BorderLayout.NORTH);
        titleBox.add(Ui.mutedLabel("Giám sát kết nối TCP Socket và cơ sở dữ liệu"), BorderLayout.SOUTH);
        header.add(titleBox, BorderLayout.WEST);

        JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        btnWrap.setOpaque(false);
        check.addActionListener(e -> refresh());
        btnWrap.add(check);
        header.add(btnWrap, BorderLayout.EAST);
        content.add(header, BorderLayout.NORTH);

        JPanel kpis = new JPanel(new GridLayout(1, 4, 14, 0));
        kpis.setOpaque(false);
        kpis.add(kpiBadgeCard("Máy chủ", statusBadge));
        kpis.add(kpiBadgeCard("Cơ sở dữ liệu", dbBadge));
        kpis.add(kpiMetricCard("Độ trễ TCP (5 lần ping)", latencyValue));
        kpis.add(kpiMetricCard("Thời gian chạy", uptimeValue));
        content.add(kpis, BorderLayout.CENTER);

        JPanel details = Ui.card(new GridBagLayout(), 18);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 4, 6, 24);
        g.anchor = GridBagConstraints.WEST;
        g.gridx = 0;
        g.gridy = 0;
        g.gridwidth = 2;
        details.add(Ui.sectionTitle("Chi tiết kết nối"), g);
        g.gridwidth = 1;
        row(details, g, "Máy chủ", server);
        row(details, g, "Giao thức", protocol);
        row(details, g, "Giờ máy chủ", time);
        row(details, g, "Kiểm tra gần nhất", lastChecked);
        content.add(details, BorderLayout.SOUTH);

        add(content, BorderLayout.NORTH);
        refresh();
    }

    @Override
    public void refreshOnShow() {
        refresh();
    }

    private static JPanel kpiBadgeCard(String title, JLabel badge) {
        JPanel card = Ui.card(new BorderLayout(0, 10), 16);
        card.add(Ui.mutedLabel(title), BorderLayout.NORTH);
        JPanel wrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        wrap.setOpaque(false);
        wrap.add(badge);
        card.add(wrap, BorderLayout.CENTER);
        return card;
    }

    private static JPanel kpiMetricCard(String title, JLabel value) {
        JPanel card = Ui.card(new BorderLayout(0, 8), 16);
        card.add(Ui.mutedLabel(title), BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private static JLabel metricLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() + 5f));
        l.setForeground(Ui.TEXT_PRIMARY);
        return l;
    }

    private static JLabel detailValue(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        l.setForeground(Ui.TEXT_PRIMARY);
        return l;
    }

    private static void row(JPanel p, GridBagConstraints g, String label, JLabel value) {
        g.gridy++;
        g.gridx = 0;
        g.weightx = 0;
        p.add(Ui.mutedLabel(label), g);
        g.gridx = 1;
        g.weightx = 1;
        p.add(value, g);
    }

    private static void applyStatusBadge(JLabel badge, String statusText) {
        boolean up = "UP".equalsIgnoreCase(statusText);
        Ui.updateBadge(badge, statusText,
                up ? Ui.SUCCESS_BG : Ui.DANGER_BG,
                up ? Ui.SUCCESS_FG : Ui.DANGER_FG);
    }

    private void refresh() {
        check.setEnabled(false);
        Ui.updateBadge(statusBadge, "Đang kiểm tra…", NEUTRAL_BG, Ui.TEXT_MUTED);
        Async.run(this, () -> {
            double sum = 0;
            for (int i = 0; i < 5; i++) sum += admin.pingMillis();
            return new Object[] {admin.health(), sum / 5};
        }, r -> {
            check.setEnabled(true);
            Health h = (Health) r[0];
            applyStatusBadge(statusBadge, h.status());
            applyStatusBadge(dbBadge, h.database());
            Duration d = Duration.ofSeconds(h.uptimeSeconds());
            uptimeValue.setText(String.format("%d giờ %02d phút %02d giây", d.toHours(), d.toMinutesPart(), d.toSecondsPart()));
            time.setText(Ui.date(h.time()));
            latencyValue.setText(String.format("%.2f ms", (Double) r[1]));
            lastChecked.setText(Ui.date(Instant.now()));
        }, err -> {
            check.setEnabled(true);
            Ui.updateBadge(statusBadge, "DOWN", Ui.DANGER_BG, Ui.DANGER_FG);
            Ui.updateBadge(dbBadge, "—", NEUTRAL_BG, Ui.TEXT_MUTED);
            lastChecked.setText(Ui.date(Instant.now()));
            Async.showError(this, err);
        });
    }
}
