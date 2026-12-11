package vn.tangthu.client.common.view;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Window;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import vn.tangthu.client.common.net.ApiError;

/**
 * Chạy lời gọi mạng ở luồng nền (không treo giao diện), rồi trả kết quả về luồng Swing (EDT).
 * Tự động đổi con trỏ chờ trên cửa sổ chứa {@code owner} khi có tác vụ đang chạy.
 * Lỗi {@code UNAUTHORIZED} — token hết hạn, tài khoản bị khóa (BR01) — đưa người dùng về màn đăng nhập.
 */
public final class Async {
    private static final Map<Window, Integer> BUSY_COUNTS = new WeakHashMap<>();
    private static volatile Runnable onSessionExpired = () -> {};

    private Async() {}

    public static void setOnSessionExpired(Runnable handler) {
        onSessionExpired = handler;
    }

    public static <T> void run(Component owner, Callable<T> task, Consumer<T> onDone) {
        run(owner, task, onDone, e -> showError(owner, e));
    }

    public static <T> void run(Component owner, Callable<T> task, Consumer<T> onDone, Consumer<ApiError> onError) {
        Window window = resolveWindow(owner);
        setBusy(window, true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    onDone.accept(get());
                } catch (ExecutionException e) {
                    Throwable c = e.getCause();
                    onError.accept(c instanceof ApiError a ? a : new ApiError("CLIENT_ERROR", String.valueOf(c)));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    setBusy(window, false);
                }
            }
        }.execute();
    }

    private static Window resolveWindow(Component owner) {
        if (owner == null) return null;
        return owner instanceof Window w ? w : SwingUtilities.getWindowAncestor(owner);
    }

    private static void setBusy(Window window, boolean busy) {
        if (window == null) return;
        Runnable update = () -> {
            int count = BUSY_COUNTS.getOrDefault(window, 0);
            if (busy) {
                if (count == 0) {
                    window.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                }
                BUSY_COUNTS.put(window, count + 1);
            } else if (count <= 1) {
                BUSY_COUNTS.remove(window);
                window.setCursor(Cursor.getDefaultCursor());
            } else {
                BUSY_COUNTS.put(window, count - 1);
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }

    public static void showError(Component owner, ApiError e) {
        if (e.isAuthFailure()) {
            Ui.error(owner, e.getMessage() + "\nVui lòng đăng nhập lại.");
            onSessionExpired.run();
        } else {
            Ui.error(owner, e.getMessage());
        }
    }
}
