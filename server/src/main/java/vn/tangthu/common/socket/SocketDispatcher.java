package vn.tangthu.common.socket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Validator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import vn.tangthu.account.model.Role;
import vn.tangthu.account.model.User;
import vn.tangthu.account.repository.UserRepository;
import vn.tangthu.admin.service.QueryAuditLog;
import vn.tangthu.admin.service.SystemErrorLog;
import vn.tangthu.admin.service.AccessAuditLog;
import vn.tangthu.common.config.AppProperties;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.common.security.AuthUser;
import vn.tangthu.common.security.JwtService;

/**
 * Bộ điều phối: nhận yêu cầu JSON đã tách khung, tìm action, xác thực, kiểm tra quyền, gọi
 * controller và đóng gói kết quả.
 *
 * <pre>
 * yêu cầu  {"id": 7, "action": "chat.ask", "token": "eyJ…", "data": {"questionId": "…"}}
 * phản hồi {"id": 7, "ok": true,  "data": {…}}
 *          {"id": 7, "ok": false, "error": {"code": "FORBIDDEN", "message": "Không đủ quyền."}}
 * </pre>
 *
 * BR01, BR02: với action cần đăng nhập, token chỉ mang userId; tài khoản được đọc lại từ CSDL ở
 * mỗi yêu cầu, nên khóa tài khoản hay đổi vai có hiệu lực ngay ở yêu cầu kế tiếp.
 */
@Component
public class SocketDispatcher {
    private static final Logger log = LoggerFactory.getLogger(SocketDispatcher.class);
    private static final Map<Role, Integer> LEVEL = Map.of(Role.USER, 0, Role.CONTENT_ADMIN, 1, Role.SYSTEM_ADMIN, 2);

    record DispatchResult(byte[] response, String reqId, String action, boolean ok, String responseDesc,
                          double elapsedMs) {}

    private record Route(Role minRole, SocketController.Handler handler) {}

    private final Map<String, Route> routes = new HashMap<>();
    private final ObjectMapper json;
    private final Validator validator;
    private final JwtService jwt;
    private final UserRepository users;
    private final String department;
    private final QueryAuditLog queryAuditLog;
    private final SystemErrorLog systemErrorLog;
    private final AccessAuditLog accessAuditLog;

    public SocketDispatcher(List<SocketController> controllers, ObjectMapper json, Validator validator,
                            JwtService jwt, UserRepository users, AppProperties props, QueryAuditLog queryAuditLog,
                            SystemErrorLog systemErrorLog, AccessAuditLog accessAuditLog) {
        this.json = json;
        this.validator = validator;
        this.jwt = jwt;
        this.users = users;
        this.department = props.department();
        this.queryAuditLog = queryAuditLog;
        this.systemErrorLog = systemErrorLog;
        this.accessAuditLog = accessAuditLog;
        SocketController.Routes registry = new SocketController.Routes() {
            public void open(String action, SocketController.Handler h) { add(action, null, h); }
            public void secured(String action, Role role, SocketController.Handler h) { add(action, role, h); }
        };
        registry.open("system.ping", r -> Map.of("pong", true));
        controllers.forEach(c -> c.register(registry));
        log.info("Giao thức socket: {} action", routes.size());
    }

    private void add(String action, Role minRole, SocketController.Handler handler) {
        if (routes.putIfAbsent(action, new Route(minRole, handler)) != null) {
            throw new IllegalStateException("Action trùng: " + action);
        }
    }

    /** Xử lý một khung yêu cầu, luôn trả về một khung phản hồi (không ném lỗi ra ngoài). */
    public byte[] handle(byte[] frame) {
        return dispatch(null, frame).response();
    }

    DispatchResult dispatch(String peer, byte[] frame) {
        MDC.put("clientIp", clientIp(peer));
        long startNs = System.nanoTime();
        JsonNode id = null;
        String reqId = "-";
        String action = "";
        String account = "anonymous";
        String roleName = "-";
        try {
            JsonNode req;
            try {
                req = json.readTree(frame);
            } catch (Exception e) {
                if (peer != null) {
                    log.info("[NHẬN   ] Client {} | #- | action=- | khung không phải JSON ({})",
                            peer, formatBytes(frame.length));
                }
                throw new ApiException("BAD_FRAME", "Thông điệp không phải JSON hợp lệ.");
            }
            if (req == null || !req.isObject()) {
                if (peer != null) {
                    log.info("[NHẬN   ] Client {} | #- | action=- | khung không phải đối tượng JSON ({})",
                            peer, formatBytes(frame.length));
                }
                throw new ApiException("BAD_FRAME", "Thông điệp phải là đối tượng JSON.");
            }
            id = req.get("id");
            reqId = id == null || id.isNull() ? "-" : id.asText("-");
            action = req.path("action").asText("");
            if ("auth.login".equals(action)) account = req.path("data").path("login").asText("unknown");
            if (peer != null) {
                log.info("[NHẬN   ] Client {} | #{} | action={} | {}",
                        peer, reqId, action.isEmpty() ? "-" : action, describeRequest(action, req, frame.length));
            }
            Route route = routes.get(action);
            if (route == null) throw new ApiException("UNKNOWN_ACTION", "Không có action '" + action + "'.");
            AuthUser me = route.minRole() == null ? null : authorize(req.path("token").asText(null), route.minRole());
            if (me != null) {
                account = me.code();
                roleName = me.role().name();
            }
            Object result = route.handler().handle(new SocketRequest(action, req.get("data"), me, json, validator));
            recordQuery(action, true, startNs);
            ObjectNode res = json.createObjectNode();
            res.set("id", id);
            res.put("ok", true);
            JsonNode dataNode = json.valueToTree(result);
            if ("auth.login".equals(action)) {
                account = dataNode.path("user").path("code").asText(account);
                roleName = dataNode.path("user").path("role").asText("-");
            }
            res.set("data", dataNode);
            byte[] responseBytes = json.writeValueAsBytes(res);
            double elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0;
            String respDesc = describeResponse(action, dataNode, responseBytes.length);
            recordAccess(peer, account, roleName, action, "THÀNH CÔNG", "-");
            return new DispatchResult(responseBytes, reqId, action, true, respDesc, elapsedMs);
        } catch (ApiException e) {
            recordQuery(action, false, startNs);
            recordError(peer, action, e.getCode(), e.getMessage());
            recordAccess(peer, account, roleName, action, "THẤT BẠI", e.getCode());
            return errorResult(id, reqId, action, e.getCode(), e.getMessage(), startNs);
        } catch (DataIntegrityViolationException e) {
            recordQuery(action, false, startNs);
            recordError(peer, action, "CONFLICT", "Dữ liệu xung đột với bản ghi đã có.");
            recordAccess(peer, account, roleName, action, "THẤT BẠI", "CONFLICT");
            log.warn("Vi phạm ràng buộc dữ liệu: {}", e.getMostSpecificCause().getMessage());
            return errorResult(id, reqId, action, "CONFLICT", "Dữ liệu xung đột với bản ghi đã có.", startNs);
        } catch (Exception e) {
            recordQuery(action, false, startNs);
            recordError(peer, action, "INTERNAL_ERROR", "Lỗi máy chủ.");
            recordAccess(peer, account, roleName, action, "THẤT BẠI", "INTERNAL_ERROR");
            log.error("Lỗi xử lý yêu cầu socket", e);
            return errorResult(id, reqId, action, "INTERNAL_ERROR", "Lỗi máy chủ.", startNs);
        } finally {
            MDC.remove("clientIp");
        }
    }

    private void recordAccess(String peer, String account, String role, String action, String result, String detail) {
        if ("system.ping".equals(action) || "system.queryLog".equals(action)
                || "system.errors".equals(action) || "system.accessLog".equals(action)) return;
        accessAuditLog.record(clientIp(peer), account, role,
                action == null || action.isBlank() ? "-" : action, result, detail);
    }

    private void recordError(String peer, String action, String code, String message) {
        systemErrorLog.record(clientIp(peer), action == null || action.isBlank() ? "-" : action, code, message);
    }

    private static String clientIp(String peer) {
        if (peer == null || peer.isBlank() || "-".equals(peer)) return "local";
        if (peer.startsWith("[")) {
            int end = peer.indexOf(']');
            return end > 0 ? peer.substring(1, end) : peer;
        }
        int colon = peer.lastIndexOf(':');
        return colon > 0 && peer.indexOf(':') == colon ? peer.substring(0, colon) : peer;
    }

    private void recordQuery(String action, boolean ok, long startNs) {
        if (action == null || action.isBlank() || "system.ping".equals(action) || "system.queryLog".equals(action)) return;
        QueryOperationCatalog.Description description = QueryOperationCatalog.forAction(action);
        queryAuditLog.record(action, description.operation(), description.tables(), ok ? "Thành công" : "Thất bại",
                (System.nanoTime() - startNs) / 1_000_000.0);
    }

    private DispatchResult errorResult(JsonNode id, String reqId, String action, String code, String message,
                                       long startNs) {
        byte[] responseBytes = error(id, code, message);
        double elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0;
        String desc = code + ": " + message + " (" + formatBytes(responseBytes.length) + ")";
        return new DispatchResult(responseBytes, reqId, action.isEmpty() ? "-" : action, false, desc, elapsedMs);
    }

    private static String describeRequest(String action, JsonNode req, int frameBytes) {
        JsonNode data = req.path("data");
        if ("document.upload".equals(action) || data.has("contentBase64")) {
            String fileName = data.path("fileName").asText("");
            return fileName.isEmpty()
                    ? "gói tệp (khung " + formatBytes(frameBytes) + ")"
                    : "gói tệp \"" + fileName + "\" (khung " + formatBytes(frameBytes) + ")";
        }
        String summary = switch (action) {
            case "auth.login" -> safeParam("login", data.path("login").asText(""));
            case "chat.ask" -> safeParam("questionId", data.path("questionId").asText(""));
            case "topic.questions" -> safeParam("topicId", data.path("topicId").asText(""));
            case "question.listForEditor" -> safeParam("topicId", data.path("topicId").asText(""));
            case "conversation.get", "document.get", "document.download", "document.delete", "topic.delete" ->
                    safeParam("id", data.path("id").asText(""));
            case "document.list", "user.list" -> safeParam("q", data.path("q").asText(""));
            default -> "";
        };
        return "gói chuỗi (" + formatBytes(frameBytes) + ")" + summary;
    }

    private static String safeParam(String key, String value) {
        if (value == null || value.isBlank()) return "";
        String trimmed = value.length() > 48 ? value.substring(0, 48) + "…" : value;
        return " [" + key + "=" + trimmed + "]";
    }

    private static String describeResponse(String action, JsonNode dataNode, int frameBytes) {
        if ("document.download".equals(action) && dataNode != null && dataNode.isObject()) {
            String fileName = dataNode.path("fileName").asText("");
            long size = dataNode.path("size").asLong(-1);
            if (!fileName.isEmpty() && size >= 0) {
                return "gói tệp \"" + fileName + "\" (" + formatBytes(size)
                        + ", khung " + formatBytes(frameBytes) + ")";
            }
        }
        return "gói chuỗi (" + formatBytes(frameBytes) + ")";
    }

    static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private AuthUser authorize(String token, Role minRole) {
        Optional<User> user = Optional.ofNullable(token).flatMap(jwt::parseUserId).flatMap(users::findById)
                .filter(u -> u.canUseSystem(department));
        User u = user.orElseThrow(() -> ApiException.unauthorized("Cần đăng nhập."));
        if (LEVEL.get(u.getRole()) < LEVEL.get(minRole)) throw ApiException.forbidden("Không đủ quyền.");
        return new AuthUser(u.getId(), u.getRole(), u.getCode());
    }

    public byte[] error(JsonNode id, String code, String message) {
        ObjectNode res = json.createObjectNode();
        res.set("id", id);
        res.put("ok", false);
        res.putObject("error").put("code", code).put("message", message);
        try {
            return json.writeValueAsBytes(res);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
