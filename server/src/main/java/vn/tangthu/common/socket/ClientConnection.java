package vn.tangthu.common.socket;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vn.tangthu.admin.service.SystemErrorLog;

/**
 * Phục vụ MỘT kết nối TCP trên một luồng riêng: lặp đọc khung yêu cầu → điều phối → ghi khung
 * phản hồi, cho tới khi client đóng kết nối, im lặng quá lâu, hoặc vi phạm giao thức.
 * Các yêu cầu trên cùng một kết nối được xử lý tuần tự, phản hồi về đúng thứ tự gửi.
 */
class ClientConnection implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(ClientConnection.class);

    private final Socket socket;
    private final SocketDispatcher dispatcher;
    private final int maxFrameBytes;
    private final SystemErrorLog systemErrors;

    ClientConnection(Socket socket, SocketDispatcher dispatcher, int maxFrameBytes, SystemErrorLog systemErrors) {
        this.socket = socket;
        this.dispatcher = dispatcher;
        this.maxFrameBytes = maxFrameBytes;
        this.systemErrors = systemErrors;
    }

    @Override
    public void run() {
        String peer = formatAddress(socket.getRemoteSocketAddress());
        String local = formatAddress(socket.getLocalSocketAddress());
        log.info("[KẾT NỐI] Client {} -> Socket phục vụ {}", peer, local);
        int served = 0;
        try (socket;
             var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
             var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
            try {
                byte[] frame;
                while ((frame = FrameCodec.read(in, maxFrameBytes)) != null) {
                    SocketDispatcher.DispatchResult result = dispatcher.dispatch(peer, frame);
                    FrameCodec.write(out, result.response());
                    log.info("[KQ] {} | {} | {}", peer, result.action(), result.ok() ? "OK" : "LỖI");
                    served++;
                }
            } catch (FrameCodec.FrameTooLargeException e) {
                systemErrors.record(clientIp(peer), "socket.frame", "FRAME_TOO_LARGE",
                        "Client gửi khung dữ liệu vượt giới hạn cho phép.");
                log.warn("[VI PHẠM] Client {} | {} — đóng kết nối", peer, e.getMessage());
                FrameCodec.write(out, dispatcher.error(null, "FRAME_TOO_LARGE", "Thông điệp vượt quá giới hạn."));
            }
        } catch (SocketTimeoutException e) {
            systemErrors.record(clientIp(peer), "socket.connection", "NETWORK_TIMEOUT",
                    "Kết nối client hết thời gian chờ.");
            log.info("[HẾT CHỜ] Client {} im lặng quá lâu — đóng kết nối", peer);
        } catch (IOException e) {
            systemErrors.record(clientIp(peer), "socket.connection", "NETWORK_DISCONNECT",
                    "Kết nối client bị ngắt bất thường.");
            log.info("[NGẮT KN] Client {} ngắt kết nối đột ngột: {}", peer, e.getMessage());
        } finally {
            log.info("[NGẮT KN] Client {} — đã phục vụ {} yêu cầu", peer, served);
        }
    }

    private static String formatAddress(SocketAddress addr) {
        if (addr == null) return "-";
        String s = addr.toString();
        return s.startsWith("/") ? s.substring(1) : s;
    }

    private static String clientIp(String peer) {
        if (peer == null || peer.isBlank()) return "-";
        if (peer.startsWith("[")) {
            int end = peer.indexOf(']');
            return end > 0 ? peer.substring(1, end) : peer;
        }
        int colon = peer.lastIndexOf(':');
        return colon > 0 && peer.indexOf(':') == colon ? peer.substring(0, colon) : peer;
    }
}
