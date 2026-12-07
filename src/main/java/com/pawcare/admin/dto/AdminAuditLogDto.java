package com.pawcare.admin.dto;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public record AdminAuditLogDto(
        Long id,
        Long organizationId,
        String organizationName,
        Long actorId,
        String actorName,
        String actorEmail,
        AuditAction action,
        String targetType,
        Long targetId,
        AuditResult result,
        String description,
        String beforeSnapshot,
        String afterSnapshot,
        Instant createdAt
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private static final Map<String, String> TARGET_TYPE_LABELS = Map.ofEntries(
            Map.entry("APPOINTMENT", "Lịch hẹn"),
            Map.entry("CARE_STEP", "Bước chăm sóc"),
            Map.entry("CARE_PHOTO", "Ảnh chăm sóc"),
            Map.entry("CUSTOMER", "Khách hàng"),
            Map.entry("EMPLOYEE", "Nhân viên"),
            Map.entry("ORGANIZATION", "Tổ chức"),
            Map.entry("ORGANIZATION_MEMBER", "Thành viên tổ chức"),
            Map.entry("ORG_JOIN_REQUEST", "Yêu cầu tham gia"),
            Map.entry("ORG_OWNERSHIP_TRANSFER", "Chuyển quyền sở hữu"),
            Map.entry("PET", "Thú cưng"),
            Map.entry("ROLE", "Vai trò"),
            Map.entry("SHIFT_ASSIGNMENT", "Phân công ca làm việc"),
            Map.entry("USER", "Người dùng"),
            Map.entry("SYSTEM", "Hệ thống")
    );

    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("id", "Mã định danh"),
            Map.entry("code", "Mã"),
            Map.entry("name", "Tên"),
            Map.entry("type", "Loại hình"),
            Map.entry("status", "Trạng thái"),
            Map.entry("phone", "Số điện thoại"),
            Map.entry("email", "Email"),
            Map.entry("address", "Địa chỉ"),
            Map.entry("timezone", "Múi giờ"),
            Map.entry("ownerId", "Mã chủ sở hữu"),
            Map.entry("ownerType", "Loại chủ sở hữu"),
            Map.entry("memberId", "Mã thành viên"),
            Map.entry("organizationId", "Mã tổ chức"),
            Map.entry("userId", "Mã người dùng"),
            Map.entry("userEmail", "Email người dùng"),
            Map.entry("memberRole", "Vai trò thành viên"),
            Map.entry("roles", "Danh sách vai trò"),
            Map.entry("addedRole", "Vai trò vừa gán"),
            Map.entry("permissions", "Danh sách quyền"),
            Map.entry("fullName", "Họ và tên"),
            Map.entry("petId", "Mã thú cưng"),
            Map.entry("petName", "Tên thú cưng"),
            Map.entry("primary", "Chủ sở hữu chính"),
            Map.entry("employeeId", "Mã hồ sơ nhân viên"),
            Map.entry("employeeCode", "Mã nhân viên"),
            Map.entry("employeeName", "Tên nhân viên"),
            Map.entry("jobTitle", "Chức danh"),
            Map.entry("employmentStatus", "Trạng thái làm việc"),
            Map.entry("linkedUserId", "Mã tài khoản liên kết"),
            Map.entry("shiftName", "Tên ca làm việc"),
            Map.entry("workDate", "Ngày làm việc"),
            Map.entry("notes", "Ghi chú"),
            Map.entry("appointmentId", "Mã lịch hẹn"),
            Map.entry("customerId", "Mã khách hàng"),
            Map.entry("customerName", "Tên khách hàng"),
            Map.entry("startAt", "Thời gian bắt đầu"),
            Map.entry("endAt", "Thời gian kết thúc"),
            Map.entry("totalDurationMinutes", "Tổng thời lượng (phút)"),
            Map.entry("estimatedTotalPrice", "Tổng chi phí dự kiến"),
            Map.entry("assignmentId", "Mã phân công"),
            Map.entry("assignmentRole", "Vai trò phụ trách"),
            Map.entry("stepId", "Mã bước chăm sóc"),
            Map.entry("title", "Tên bước"),
            Map.entry("photoId", "Mã ảnh"),
            Map.entry("imageType", "Loại ảnh"),
            Map.entry("originalFilename", "Tên tệp ảnh"),
            Map.entry("contentType", "Định dạng"),
            Map.entry("fileSize", "Dung lượng (byte)"),
            Map.entry("note", "Ghi chú")
    );

    private static final Map<String, String> VALUE_LABELS = Map.ofEntries(
            Map.entry("ACTIVE", "Đang hoạt động"),
            Map.entry("INACTIVE", "Ngừng hoạt động"),
            Map.entry("LOCKED", "Đã khóa"),
            Map.entry("ARCHIVED", "Đã lưu trữ"),
            Map.entry("PENDING", "Chờ xử lý"),
            Map.entry("CONFIRMED", "Đã xác nhận"),
            Map.entry("IN_PROGRESS", "Đang thực hiện"),
            Map.entry("COMPLETED", "Đã hoàn thành"),
            Map.entry("CANCELLED", "Đã hủy"),
            Map.entry("SKIPPED", "Đã bỏ qua"),
            Map.entry("NO_SHOW", "Khách không đến"),
            Map.entry("SCHEDULED", "Đã phân công"),
            Map.entry("WORKING", "Đang làm ca"),
            Map.entry("OFF", "Nghỉ ca"),
            Map.entry("ABSENT", "Vắng mặt"),
            Map.entry("ON_LEAVE", "Đang nghỉ phép"),
            Map.entry("RESIGNED", "Đã nghỉ việc"),
            Map.entry("LEFT", "Đã rời tổ chức"),
            Map.entry("REMOVED", "Đã gỡ khỏi tổ chức"),
            Map.entry("PRIMARY", "Phụ trách chính"),
            Map.entry("ASSISTANT", "Hỗ trợ"),
            Map.entry("UNASSIGNED", "Đã gỡ phân công"),
            Map.entry("PET_SHOP", "Cửa hàng thú cưng"),
            Map.entry("HOUSEHOLD", "Hộ gia đình"),
            Map.entry("CUSTOMER", "Khách hàng"),
            Map.entry("ORGANIZATION", "Tổ chức"),
            Map.entry("OWNER", "Chủ sở hữu"),
            Map.entry("MANAGER", "Quản lý"),
            Map.entry("STAFF", "Nhân viên"),
            Map.entry("MEMBER", "Thành viên"),
            Map.entry("BEFORE", "Ảnh trước khi chăm sóc"),
            Map.entry("AFTER", "Ảnh sau khi chăm sóc"),
            Map.entry("OTHER", "Ảnh bổ sung")
    );

    public record SnapshotField(String label, String value) {
    }

    public static AdminAuditLogDto from(AdminAuditLog entity) {
        return from(entity, null);
    }

    public static AdminAuditLogDto from(AdminAuditLog entity, String organizationName) {
        return new AdminAuditLogDto(
                entity.getId(),
                entity.getOrganizationId(),
                organizationName,
                entity.getActorId(),
                entity.getActorName(),
                entity.getActorEmail(),
                entity.getAction(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getResult(),
                entity.getDescription(),
                entity.getBeforeSnapshot(),
                entity.getAfterSnapshot(),
                entity.getCreatedAt()
        );
    }

    public static String targetTypeDisplayName(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return "Hệ thống";
        }
        String normalized = rawType.trim().toUpperCase(Locale.ROOT);
        return TARGET_TYPE_LABELS.getOrDefault(normalized, rawType);
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }

    public String targetTypeLabel() {
        return targetTypeDisplayName(targetType);
    }

    public String targetLabel() {
        String label = targetTypeDisplayName(targetType);
        if (targetId == null) {
            return label;
        }
        return label + " #" + targetId;
    }

    public String organizationLabel() {
        if (organizationId == null) {
            return "Hệ thống";
        }
        if (organizationName != null && !organizationName.isBlank()) {
            return organizationName;
        }
        return "Tổ chức #" + organizationId;
    }

    public boolean hasSnapshots() {
        return (beforeSnapshot != null && !beforeSnapshot.isBlank())
                || (afterSnapshot != null && !afterSnapshot.isBlank());
    }

    public List<SnapshotField> beforeSnapshotFields() {
        return parseSnapshotFields(beforeSnapshot);
    }

    public List<SnapshotField> afterSnapshotFields() {
        return parseSnapshotFields(afterSnapshot);
    }

    private static List<SnapshotField> parseSnapshotFields(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            Map<String, Object> map = JSON_MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {});
            List<SnapshotField> fields = new ArrayList<>();
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                if (entry.getValue() == null) {
                    continue;
                }
                String label = FIELD_LABELS.getOrDefault(entry.getKey(), entry.getKey());
                String formattedValue = formatSnapshotValue(entry.getValue());
                if (!formattedValue.isBlank()) {
                    fields.add(new SnapshotField(label, formattedValue));
                }
            }
            return fields;
        } catch (Exception ex) {
            return List.of(new SnapshotField("Nội dung", json));
        }
    }

    private static String formatSnapshotValue(Object raw) {
        if (raw == null) {
            return "";
        }
        if (raw instanceof Boolean b) {
            return b ? "Có" : "Không";
        }
        if (raw instanceof Collection<?> col) {
            if (col.isEmpty()) {
                return "Không có";
            }
            return col.stream()
                    .map(AdminAuditLogDto::formatSnapshotValue)
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.joining(", "));
        }
        String str = String.valueOf(raw).trim();
        return VALUE_LABELS.getOrDefault(str, str);
    }
}
