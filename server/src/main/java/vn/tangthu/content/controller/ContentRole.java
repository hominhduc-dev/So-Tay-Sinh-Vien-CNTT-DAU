package vn.tangthu.content.controller;

import vn.tangthu.account.model.Role;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.common.socket.SocketRequest;

final class ContentRole {
    private ContentRole() {}
    static void requireEditor(SocketRequest request) {
        if (request.me() == null || request.me().role() != Role.CONTENT_ADMIN)
            throw ApiException.forbidden("Chỉ giáo vụ khoa được thao tác nội dung.");
    }
}
