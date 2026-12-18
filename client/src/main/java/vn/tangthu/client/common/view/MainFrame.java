package vn.tangthu.client.common.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import vn.tangthu.client.content.controller.RagGapController;
import vn.tangthu.client.content.view.RagGapsPanel;
import vn.tangthu.client.account.controller.AuthController;
import vn.tangthu.client.account.model.Role;
import vn.tangthu.client.account.model.Session;
import vn.tangthu.client.account.model.User;
import vn.tangthu.client.account.view.ChangePasswordDialog;
import vn.tangthu.client.account.view.LoginPanel;
import vn.tangthu.client.account.view.ProfileDialog;
import vn.tangthu.client.admin.controller.AdminController;
import vn.tangthu.client.admin.view.HealthPanel;
import vn.tangthu.client.admin.view.QueryLogPanel;
import vn.tangthu.client.admin.view.SystemErrorsPanel;
import vn.tangthu.client.admin.view.AccessLogPanel;
import vn.tangthu.client.admin.view.UsersPanel;
import vn.tangthu.client.chat.controller.ChatController;
import vn.tangthu.client.chat.view.ChatPanel;
import vn.tangthu.client.common.net.SocketClient;
import vn.tangthu.client.content.controller.DocumentController;
import vn.tangthu.client.content.controller.QuestionController;
import vn.tangthu.client.content.controller.TopicController;
import vn.tangthu.client.content.view.ContentPanel;
import vn.tangthu.client.content.view.DocumentsPanel;

/** Cửa sổ chính: màn đăng nhập ↔ các tab chức năng, hiện theo vai người dùng. */
public class MainFrame extends JFrame {
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private final LoginPanel loginPanel;
    private JPanel mainPanel;
    private Session session;
    private Timer ragAlertTimer;
    private SwingWorker<Integer, Void> ragAlertCheck;

    public MainFrame(String host, int port) {
        super("Sổ Tay Sinh Viên CNTT");
        loginPanel = new LoginPanel(host, port, this::showMain);
        root.add(loginPanel, "login");
        setContentPane(root);
        setSize(1280, 800);
        setMinimumSize(new Dimension(1024, 660));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        Async.setOnSessionExpired(this::logout);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopRagAlerts();
                if (session != null) session.client().close();
            }
        });
    }

    private void showMain(Session s) {
        this.session = s;
        SocketClient c = s.client();
        User u = s.user();
        AuthController auth = new AuthController(c);
        TopicController topics = new TopicController(c);
        DocumentController documents = new DocumentController(c);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setBackground(Ui.SURFACE);
        tabs.addTab("Hỏi đáp", new ChatPanel(new ChatController(c), topics, documents));
        tabs.addTab("Tài liệu", new DocumentsPanel(documents, u.role() == Role.CONTENT_ADMIN));
        if (u.role().atLeast(Role.CONTENT_ADMIN)) {
            tabs.addTab("Soạn nội dung", new ContentPanel(topics, new QuestionController(c), documents,
                    u.role() == Role.SYSTEM_ADMIN));
        }
        if (u.role() == Role.CONTENT_ADMIN) {
            var gaps = new RagGapController(c);
            var panel = new RagGapsPanel(gaps);
            tabs.addTab(RagGapsPanel.TITLE, panel);
            startRagAlerts(s, tabs, panel, gaps);
        }
        if (u.role().atLeast(Role.SYSTEM_ADMIN)) {
            AdminController admin = new AdminController(c);
            tabs.addTab("Tài khoản", new UsersPanel(admin));
            tabs.addTab("Hệ thống", new HealthPanel(admin, c.address()));
            tabs.addTab("Giám sát CSDL", new QueryLogPanel(admin));
            tabs.addTab("Giám sát lỗi", new SystemErrorsPanel(admin));
            tabs.addTab("Giám sát truy cập", new AccessLogPanel(admin));
        }
        // Gắn listener sau khi thêm hết tab để không tải trùng lúc khởi tạo.
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() instanceof Refreshable r) {
                r.refreshOnShow();
            }
        });

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setBackground(Ui.SURFACE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Ui.BORDER),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        brand.setOpaque(false);
        JLabel appTitle = Ui.title("Sổ Tay Sinh Viên CNTT");
        appTitle.setForeground(Ui.PRIMARY);
        brand.add(appTitle);
        JLabel conn = new JLabel("<html><font color='#137333'>●</font> <font color='#64748B'>"
                + Ui.esc(c.address()) + "</font></html>");
        conn.setToolTipText("Đang kết nối TCP socket tới " + c.address());
        brand.add(conn);
        header.add(brand, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(new JLabel("<html><b>" + Ui.esc(u.fullName()) + "</b> <font color='#64748B'>· "
                + Ui.esc(u.code()) + "</font></html>"));
        right.add(Ui.badge(u.role().toString(), Ui.PRIMARY_SOFT, Ui.PRIMARY));

        JButton me = Ui.subtleButton("Hồ sơ");
        me.setToolTipText("Thông tin cá nhân");
        me.addActionListener(e -> ProfileDialog.show(this, auth));
        JButton pw = Ui.subtleButton("Đổi mật khẩu");
        pw.addActionListener(e -> ChangePasswordDialog.show(this, auth));
        JButton out = Ui.dangerButton("Đăng xuất");
        out.addActionListener(e -> logout());
        right.add(me);
        right.add(pw);
        right.add(out);
        header.add(right, BorderLayout.EAST);

        mainPanel = new JPanel(new BorderLayout());
        mainPanel.setBackground(Ui.BG_APP);
        mainPanel.add(header, BorderLayout.NORTH);
        mainPanel.add(tabs, BorderLayout.CENTER);
        root.add(mainPanel, "main");
        cards.show(root, "main");
        if (tabs.getSelectedComponent() instanceof Refreshable refreshable) {
            refreshable.refreshOnShow();
        }
        setTitle("Sổ Tay Sinh Viên CNTT — " + u.fullName());
    }

    private void startRagAlerts(Session current, JTabbedPane tabs, RagGapsPanel panel, RagGapController gaps) {
        stopRagAlerts();
        ragAlertTimer = new Timer(60_000, e -> {
            if (session != current || (ragAlertCheck != null && !ragAlertCheck.isDone())) return;
            ragAlertCheck = new SwingWorker<>() {
                @Override protected Integer doInBackground() { return gaps.alertCount(); }

                @Override protected void done() {
                    if (isCancelled() || session != current) return;
                    try {
                        int n = get();
                        int i = tabs.indexOfComponent(panel);
                        if (i >= 0) tabs.setTitleAt(i, RagGapsPanel.TITLE + (n > 0 ? " · " + n + " ưu tiên" : ""));
                    } catch (java.util.concurrent.ExecutionException ignored) {
                        // Old or RAG-disabled servers may not provide this preview. No repeated dialogs.
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
            };
            ragAlertCheck.execute();
        });
        ragAlertTimer.setInitialDelay(250);
        ragAlertTimer.start();
    }

    private void stopRagAlerts() {
        if (ragAlertTimer != null) { ragAlertTimer.stop(); ragAlertTimer = null; }
        if (ragAlertCheck != null) { ragAlertCheck.cancel(false); ragAlertCheck = null; }
    }

    /** UC02 — đăng xuất: đóng kết nối TCP, quay về màn đăng nhập. */
    public void logout() {
        if (session == null) return;
        stopRagAlerts();
        session.client().close();
        session = null;
        if (mainPanel != null) root.remove(mainPanel);
        mainPanel = null;
        cards.show(root, "login");
        setTitle("Sổ Tay Sinh Viên CNTT");
        loginPanel.focusLogin();
    }
}
