package vn.tangthu.common.socket;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import vn.tangthu.common.config.AppProperties;
import vn.tangthu.admin.service.SystemErrorLog;

/**
 * Máy chủ TCP: mở {@link ServerSocket} ở cổng {@code app.socket.port} (mặc định 9090), một luồng
 * chấp nhận kết nối, mỗi kết nối được giao cho một luồng trong thread pool ({@link ClientConnection}).
 * Chạy cùng vòng đời ứng dụng Spring: mở khi khởi động, đóng gọn khi tắt.
 */
@Component
public class SocketServer implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(SocketServer.class);

    private final SocketDispatcher dispatcher;
    private final AppProperties.Socket cfg;
    private final SystemErrorLog systemErrors;
    private final AtomicInteger seq = new AtomicInteger();
    private ServerSocket server;
    private ExecutorService workers;
    private Thread acceptor;
    private volatile boolean running;

    public SocketServer(SocketDispatcher dispatcher, AppProperties props, SystemErrorLog systemErrors) {
        this.dispatcher = dispatcher;
        this.cfg = props.socket();
        this.systemErrors = systemErrors;
    }

    @Override
    public void start() {
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(cfg.port()), 100);
        } catch (IOException e) {
            throw new IllegalStateException("Không mở được cổng TCP " + cfg.port(), e);
        }
        workers = Executors.newFixedThreadPool(cfg.threads(), r -> {
            Thread t = new Thread(r, "socket-client-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        running = true;
        acceptor = new Thread(this::acceptLoop, "socket-acceptor");
        acceptor.start();
        log.info("Máy chủ TCP socket lắng nghe ở cổng {} ({} luồng phục vụ)", getPort(), cfg.threads());
        logServingAddresses();
    }

    /**
     * In địa chỉ IP và cổng mà client trong LAN dùng để kết nối tới socket phục vụ.
     *
     * <p>Server {@code bind} vào mọi giao diện mạng, nên mọi địa chỉ IPv4 liệt kê dưới đây đều
     * nhận được kết nối. Máy cài Docker, Hyper-V, VMware hay WSL thường có thêm vài card ảo với
     * IP riêng mà máy khác trong phòng không tới được, nên địa chỉ thật sự nên dùng được đánh dấu
     * và đưa lên đầu.
     *
     * <p>Khi chạy trong container, tiến trình chỉ thấy card ảo của container (ví dụ
     * {@code 172.18.0.3}): máy khác trong LAN không tới được địa chỉ đó, mà phải nối vào IP LAN
     * của máy chủ, nơi Docker chuyển tiếp cổng vào container. Container không tự biết IP này, nên
     * banner nói rõ điều đó, trừ khi {@code SERVER_PUBLIC_HOST} được đặt sẵn. Cổng phía máy chủ
     * lấy từ {@code SERVER_PUBLIC_PORT} (docker-compose truyền {@code SOCKET_PORT} vào đây), vì nó
     * có thể khác cổng 9090 bên trong container.
     */
    private void logServingAddresses() {
        String publicHost = env("SERVER_PUBLIC_HOST");
        int publicPort = parsePort(env("SERVER_PUBLIC_PORT"), getPort());
        boolean inContainer = runningInContainer();
        InetAddress primary = (publicHost == null && !inContainer) ? routableAddress() : null;

        List<String> rows = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress() || addr.isLinkLocalAddress()) {
                        continue;
                    }
                    boolean isPrimary = addr.equals(primary);
                    String row = "%-15s : %-5d  (%s)%s".formatted(addr.getHostAddress(), getPort(),
                            ni.getDisplayName(), isPrimary ? "   <-- dùng địa chỉ này" : "");
                    if (isPrimary) {
                        rows.add(0, row);
                    } else {
                        rows.add(row);
                    }
                }
            }
        } catch (SocketException e) {
            log.warn("Không đọc được danh sách giao diện mạng: {}", e.getMessage());
        }

        String line = "=".repeat(72);
        String indent = "                   ";
        StringBuilder b = new StringBuilder("\n").append(line).append('\n');
        b.append("  MÁY CHỦ TCP SOCKET ĐANG PHỤC VỤ").append(inContainer ? " (trong Docker)" : "")
         .append('\n').append(line).append('\n');

        if (publicHost != null) {
            b.append("  Địa chỉ LAN    : %-15s : %-5d  (SERVER_PUBLIC_HOST)   <-- dùng địa chỉ này\n"
                    .formatted(publicHost, publicPort));
        } else if (inContainer) {
            b.append("  Địa chỉ LAN    : IP LAN của máy chủ : %d   <-- chạy ipconfig trên máy chủ để xem\n"
                    .formatted(publicPort));
        }

        if (inContainer) {
            for (int i = 0; i < rows.size(); i++) {
                b.append(i == 0 ? "  IP container   : " : indent).append(rows.get(i)).append('\n');
            }
            b.append(indent).append("chỉ dùng trong mạng Docker, máy khác KHÔNG nối được\n");
        } else if (rows.isEmpty()) {
            if (publicHost == null) {
                b.append("  Địa chỉ LAN    : không tìm thấy giao diện mạng đang bật\n");
            }
        } else {
            String label = publicHost == null ? "  Địa chỉ LAN    : " : "  Card mạng khác : ";
            for (int i = 0; i < rows.size(); i++) {
                b.append(i == 0 ? label : indent).append(rows.get(i)).append('\n');
            }
        }

        b.append("  Trên máy này   : %-15s : %d\n".formatted("127.0.0.1", publicPort));
        b.append("  Giao thức      : TCP Socket (khung 4 byte độ dài + chuỗi JSON / tệp base64)\n");
        b.append("  Luồng phục vụ  : ").append(cfg.threads()).append('\n');
        b.append("  Khung tối đa   : ").append(cfg.maxFrameMb()).append(" MB\n");

        String clientHost = publicHost != null ? publicHost
                : primary != null ? primary.getHostAddress()
                : inContainer ? "<IP-LAN-máy-chủ>" : null;
        if (clientHost != null) {
            b.append("  Client kết nối : java -jar tangthu-client.jar ")
             .append(clientHost).append(' ').append(publicPort).append('\n');
        }
        if (inContainer && publicHost == null) {
            b.append("  Gợi ý          : khởi động bằng scripts\\chay-server.ps1 để tự điền IP LAN vào đây\n");
        }
        b.append(line);
        log.info(b.toString());
    }

    /** Biến môi trường đã bỏ khoảng trắng; {@code null} nếu không đặt hoặc rỗng. */
    private static String env(String name) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? null : v.strip();
    }

    private static int parsePort(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            int p = Integer.parseInt(value);
            return p > 0 && p <= 65535 ? p : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Docker tạo {@code /.dockerenv}, Podman tạo {@code /run/.containerenv} trong mọi container. */
    private static boolean runningInContainer() {
        return Files.exists(Path.of("/.dockerenv")) || Files.exists(Path.of("/run/.containerenv"));
    }

    /**
     * Địa chỉ IPv4 của giao diện mà hệ điều hành thật sự dùng để ra ngoài mạng.
     *
     * <p>{@code DatagramSocket.connect} với UDP <em>không gửi gói tin nào</em>, chỉ bảo nhân hệ
     * điều hành chọn tuyến; nhờ đó cách này chạy được cả khi LAN không có Internet. Dùng nó thay
     * {@code InetAddress.getLocalHost()}, vốn hay trả về IP của card ảo hoặc của loopback.
     * Trả {@code null} nếu máy không có tuyến mặc định.
     */
    private static InetAddress routableAddress() {
        try (DatagramSocket probe = new DatagramSocket()) {
            probe.connect(InetAddress.getByName("8.8.8.8"), 53);
            InetAddress local = probe.getLocalAddress();
            boolean usable = local != null && local instanceof Inet4Address
                    && !local.isAnyLocalAddress() && !local.isLoopbackAddress();
            return usable ? local : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void acceptLoop() {
        int maxFrame = cfg.maxFrameMb() * 1024 * 1024;
        int idleMs = cfg.idleTimeout() == null ? 0 : (int) cfg.idleTimeout().toMillis();
        while (running) {
            try {
                Socket client = server.accept();          // chặn cho tới khi có client nối tới
                client.setTcpNoDelay(true);
                client.setSoTimeout(idleMs);
                workers.execute(new ClientConnection(client, dispatcher, maxFrame, systemErrors));
            } catch (SocketException e) {
                if (running) {
                    systemErrors.record("-", "socket.accept", "NETWORK_ACCEPT", "Server gặp lỗi khi nhận kết nối client.");
                    log.warn("Lỗi chấp nhận kết nối: {}", e.getMessage());
                }
            } catch (IOException e) {
                systemErrors.record("-", "socket.accept", "NETWORK_ACCEPT", "Server gặp lỗi khi nhận kết nối client.");
                log.warn("Lỗi chấp nhận kết nối: {}", e.getMessage());
            }
        }
    }

    @Override
    public void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
            // đang tắt
        }
        if (workers != null) {
            workers.shutdownNow();
            try {
                workers.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        log.info("Đã đóng máy chủ TCP socket");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Cổng thực sự đang lắng nghe (khác cấu hình khi cấu hình là 0). */
    public int getPort() {
        return server == null ? -1 : server.getLocalPort();
    }
}
