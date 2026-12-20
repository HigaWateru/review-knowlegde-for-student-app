package com.eduplatform.backend.common.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Chưa xác thực hoặc phiên đăng nhập hết hạn."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không đúng."),
    ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa."),
    ACCOUNT_PENDING_APPROVAL(HttpStatus.FORBIDDEN, "Tài khoản Giáo viên đang chờ Admin phê duyệt."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện hành động này."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên yêu cầu."),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Dữ liệu đã tồn tại."),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ."),
    INVALID_STATE_TRANSITION(HttpStatus.BAD_REQUEST, "Chuyển đổi trạng thái không hợp lệ."),
    AI_REFERENCE_ANSWER_REQUIRED(HttpStatus.BAD_REQUEST, "Câu hỏi chế độ AI chấm bắt buộc phải có đáp án mẫu (referenceAnswer)."),
    CLOSED_MODE_DURATION_REQUIRED(HttpStatus.BAD_REQUEST, "Chế độ Đóng bắt buộc phải cài đặt thời gian làm bài."),
    EXAM_ATTEMPT_EXPIRED(HttpStatus.CONFLICT, "Thời gian làm bài đã kết thúc, hệ thống đã tự động nộp bài."),
    EXAM_ATTEMPT_ALREADY_SUBMITTED(HttpStatus.CONFLICT, "Bài làm này đã được nộp."),
    MAX_ATTEMPTS_REACHED(HttpStatus.CONFLICT, "Bạn đã hết lượt làm bài cho đề này."),
    ASSIGNMENT_NOT_OPEN(HttpStatus.BAD_REQUEST, "Bài tập chưa đến giờ mở hoặc đã quá hạn nộp."),
    REJECT_COMMENT_REQUIRED(HttpStatus.BAD_REQUEST, "Từ chối đề bắt buộc phải nhập lý do."),
    STORAGE_INVALID_FILE(HttpStatus.BAD_REQUEST, "Định dạng hoặc dung lượng ảnh không hợp lệ (chỉ hỗ trợ JPEG/PNG/WEBP tối đa 5MB)."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi hệ thống.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
