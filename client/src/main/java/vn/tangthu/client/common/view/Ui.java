package vn.tangthu.client.common.view;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.text.JTextComponent;

/** Bảng màu, chủ đề FlatLaf và tiện ích giao diện dùng chung. */
public final class Ui {
    public static final Color PRIMARY = new Color(0x1F4E79);
    public static final Color PRIMARY_SOFT = new Color(0xEBF2F8);
    public static final Color BG_APP = new Color(0xF4F6F9);
    public static final Color SURFACE = Color.WHITE;
    public static final Color BORDER = new Color(0xD8E0EA);
    public static final Color TEXT_PRIMARY = new Color(0x0F172A);
    public static final Color TEXT_MUTED = new Color(0x64748B);
    public static final Color SUCCESS_BG = new Color(0xE6F4EA);
    public static final Color SUCCESS_FG = new Color(0x137333);
    public static final Color DANGER_BG = new Color(0xFCE8E6);
    public static final Color DANGER_FG = new Color(0xB3261E);
    public static final Color WARN_BG = new Color(0xFFF4CE);
    public static final Color WARN_FG = new Color(0x7A5B00);

    private static final String STYLE_PRIMARY_BTN =
            "background: #1F4E79; foreground: #FFFFFF; hoverBackground: #183E61; "
                    + "pressedBackground: #12304C; focusedBackground: #183E61; borderWidth: 0; font: bold";
    private static final String STYLE_DANGER_BTN =
            "background: #FCE8E6; foreground: #B3261E; hoverBackground: #F8D2CE; "
                    + "pressedBackground: #F3BCB6; borderColor: #F2B8B5; borderWidth: 1";
    private static final String STYLE_SUBTLE_BTN =
            "background: #FFFFFF; foreground: #0F172A; hoverBackground: #F1F5F9; "
                    + "pressedBackground: #E2E8F0; borderColor: #D0D7E2; borderWidth: 1";

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    private Ui() {}

    /** Cài đặt giao diện FlatLaf thống nhất cho toàn bộ ứng dụng. */
    public static void installTheme() {
        FlatLaf.setGlobalExtraDefaults(Map.of(
                "@accentColor", "#1F4E79",
                "@background", "#F4F6F9"
        ));
        FlatLightLaf.setup();

        UIManager.put("Component.arc", 8);
        UIManager.put("Button.arc", 8);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("CheckBox.arc", 4);

        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.width", 10);

        UIManager.put("TabbedPane.tabHeight", 38);
        UIManager.put("TabbedPane.tabSelectionHeight", 3);
        UIManager.put("TabbedPane.selectedBackground", SURFACE);
        UIManager.put("TabbedPane.contentSeparatorColor", BORDER);

        UIManager.put("Table.rowHeight", 32);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.gridColor", new Color(0xEDF1F5));
    }

    public static String date(Instant t) {
        return t == null ? "" : DATE.format(t);
    }

    public static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() + 6f));
        l.setForeground(TEXT_PRIMARY);
        return l;
    }

    public static JLabel sectionTitle(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() + 2f));
        l.setForeground(TEXT_PRIMARY);
        return l;
    }

    public static JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT_MUTED);
        return l;
    }

    public static JButton primaryButton(String text) {
        return styleButton(new JButton(text), STYLE_PRIMARY_BTN);
    }

    public static JButton dangerButton(String text) {
        return styleButton(new JButton(text), STYLE_DANGER_BTN);
    }

    public static JButton subtleButton(String text) {
        return styleButton(new JButton(text), STYLE_SUBTLE_BTN);
    }

    public static JButton applyDangerStyle(JButton b) {
        return styleButton(b, STYLE_DANGER_BTN);
    }

    public static JButton applySubtleStyle(JButton b) {
        return styleButton(b, STYLE_SUBTLE_BTN);
    }

    private static JButton styleButton(JButton b, String style) {
        b.putClientProperty(FlatClientProperties.STYLE, style);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static JPanel card(LayoutManager layout, int padPx) {
        JPanel p = new JPanel(layout);
        p.setBackground(SURFACE);
        p.putClientProperty(FlatClientProperties.STYLE, "arc: 12; background: #FFFFFF");
        p.setBorder(new FlatLineBorder(new Insets(padPx, padPx, padPx, padPx), BORDER, 1f, 12));
        return p;
    }

    public static JLabel badge(String text, Color bg, Color fg) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, Math.max(11f, l.getFont().getSize2D() - 1f)));
        l.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        updateBadge(l, text, bg, fg);
        return l;
    }

    public static void updateBadge(JLabel label, String text, Color bg, Color fg) {
        label.setText(text);
        label.setOpaque(true);
        label.setBackground(bg);
        label.setForeground(fg);
        label.putClientProperty(FlatClientProperties.STYLE, "arc: 999");
    }

    public static <T extends JTextComponent> T placeholder(T field, String text) {
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, text);
        if (field instanceof JTextField && !(field instanceof JPasswordField)) {
            field.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        }
        return field;
    }

    public static JPasswordField enableReveal(JPasswordField field) {
        field.putClientProperty(FlatClientProperties.STYLE, "showRevealButton: true");
        return field;
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(32);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.setGridColor(new Color(0xEDF1F5));
        table.putClientProperty(FlatClientProperties.STYLE,
                "selectionBackground: #EBF2F8; selectionForeground: #0F172A; "
                        + "selectionInactiveBackground: #F1F5F9; selectionInactiveForeground: #0F172A");
        JTableHeader header = table.getTableHeader();
        if (header != null) {
            header.setFont(header.getFont().deriveFont(Font.BOLD));
            header.setReorderingAllowed(false);
        }
    }

    public static DefaultTableCellRenderer statusCellRenderer(Function<Object, Color> fgResolver) {
        return new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                l.setFont(l.getFont().deriveFont(Font.BOLD));
                l.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                Color fg = fgResolver.apply(value);
                l.setForeground(fg != null ? fg : TEXT_PRIMARY);
                return l;
            }
        };
    }

    public static <T extends JComponent> T pad(T c, int px) {
        c.setBorder(BorderFactory.createEmptyBorder(px, px, px, px));
        return c;
    }

    public static void info(Component owner, String message) {
        JOptionPane.showMessageDialog(owner, message, "Thông báo", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void error(Component owner, String message) {
        JOptionPane.showMessageDialog(owner, message, "Lỗi", JOptionPane.ERROR_MESSAGE);
    }

    public static boolean confirm(Component owner, String message) {
        return JOptionPane.showConfirmDialog(owner, message, "Xác nhận",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
    }
}
