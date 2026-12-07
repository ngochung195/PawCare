package com.pawcare.care.controller;

import com.pawcare.care.dto.AvailabilityMode;
import com.pawcare.care.dto.CareScheduleAvailabilityResponse;
import com.pawcare.care.service.CareScheduleAvailabilityService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/care/api")
public class CareAvailabilityApiController {

    private final CareScheduleAvailabilityService availabilityService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public CareAvailabilityApiController(
            CareScheduleAvailabilityService availabilityService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.availabilityService = availabilityService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping("/availability")
    public ResponseEntity<CareScheduleAvailabilityResponse> getAvailability(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "mode") AvailabilityMode mode,
            @RequestParam(name = "date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "catalogIds", required = false) List<Long> catalogIds,
            @RequestParam(name = "assignedTo", required = false) Long assignedTo,
            @RequestParam(name = "startTime", required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime startTime,
            @RequestParam(name = "excludeTaskId", required = false) Long excludeTaskId
    ) {
        Long householdId = activeHouseholdResolver
                .resolveActiveHouseholdId(currentUser.getUserId(), session)
                .orElseThrow(() -> new AccessDeniedHouseholdException(
                        "Bạn chưa thuộc hộ gia đình nào đang hoạt động."
                ));

        CareScheduleAvailabilityResponse response = availabilityService.checkAvailability(
                currentUser.getUserId(),
                householdId,
                mode,
                date,
                catalogIds,
                assignedTo,
                startTime,
                excludeTaskId
        );
        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessRule(BusinessRuleException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse("BAD_REQUEST", ex.getMessage()));
    }

    @ExceptionHandler({AccessDeniedHouseholdException.class, AccessDeniedException.class})
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiErrorResponse("FORBIDDEN", ex.getMessage()));
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ApiErrorResponse> handleInvalidParams(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse(
                        "INVALID_PARAMETER",
                        "Tham số truy vấn lịch trống không hợp lệ (kiểm tra lại mode, date, startTime, catalogIds)."
                ));
    }

    public record ApiErrorResponse(String code, String message) {
    }
}
