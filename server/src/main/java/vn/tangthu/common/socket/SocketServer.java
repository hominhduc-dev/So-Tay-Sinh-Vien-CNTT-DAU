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
    private final AtomicInteger seq = new AtomicInteger();
    private ServerSocket server;
    private ExecutorService workers;
    private Thread acceptor;
    private volatile boolean running;

    public SocketServer(SocketDispatcher dispatcher, AppProperties props) {
        this.dispatcher = dispatcher;
        this.cfg = props.socket();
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
     */
    private void logServingAddresses() {
        InetAddress primary = routableAddress();
        List<String> lan = new ArrayList<>();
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
                        lan.add(0, row);
                    } else {
                        lan.add(row);
                    }
                }
            }
        } catch (SocketException e) {
            log.warn("Không đọc được danh sách giao diện mạng: {}", e.getMessage());
        }

        String line = "=".repeat(72);
        StringBuilder b = new StringBuilder("\n").append(line).append('\n');
        b.append("  MÁY CHỦ TCP SOCKET ĐANG PHỤC VỤ\n").append(line).append('\n');
        if (lan.isEmpty()) {
            b.append("  Địa chỉ LAN    : không tìm thấy giao diện mạng đang bật\n");
        } else {
            for (int i = 0; i < lan.size(); i++) {
                b.append(i == 0 ? "  Địa chỉ LAN    : " : "                   ").append(lan.get(i)).append('\n');
            }
        }
        b.append("  Trên máy này   : %-15s : %d\n".formatted("127.0.0.1", getPort()));
        b.append("  Luồng phục vụ  : ").append(cfg.threads()).append('\n');
        b.append("  Khung tối đa   : ").append(cfg.maxFrameMb()).append(" MB\n");
        if (primary != null) {
            b.append("  Client kết nối : java -jar tangthu-client.jar ")
             .append(primary.getHostAddress()).append(' ').append(getPort()).append('\n');
        }
        b.append(line);
        log.info(b.toString());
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
                workers.execute(new ClientConnection(client, dispatcher, maxFrame));
            } catch (SocketException e) {
                if (running) log.warn("Lỗi chấp nhận kết nối: {}", e.getMessage());
            } catch (IOException e) {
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
