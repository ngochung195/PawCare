package com.pawcare.care.controller;

import com.pawcare.care.dto.CareTaskChecklistResponse;
import com.pawcare.care.dto.CareTaskStepDto;
import com.pawcare.care.service.CareTaskStepService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/care/api/tasks/{taskId}/steps")
public class CareTaskStepApiController {

    private final CareTaskStepService stepService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public CareTaskStepApiController(
            CareTaskStepService stepService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.stepService = stepService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping
    public ResponseEntity<CareTaskChecklistResponse> getChecklist(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        return ResponseEntity.ok(stepService.getChecklist(currentUser.getUserId(), householdId, taskId));
    }

    @PostMapping
    public ResponseEntity<CareTaskStepDto> addAdHocStep(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestBody CreateStepPayload payload
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskStepDto created = stepService.addAdHocStep(
                currentUser.getUserId(),
                householdId,
                taskId,
                payload != null ? payload.title() : null,
                payload != null ? payload.instructions() : null,
                payload != null ? payload.estimatedMinutes() : null,
                payload != null && Boolean.TRUE.equals(payload.requirePhoto())
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{stepId}")
    public ResponseEntity<CareTaskStepDto> updateStep(
            @PathVariable Long taskId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestBody UpdateStepPayload payload
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskStepDto updated = stepService.updateStepContent(
                currentUser.getUserId(),
                householdId,
                taskId,
                stepId,
                payload != null ? payload.title() : null,
                payload != null ? payload.instructions() : null,
                payload != null ? payload.notes() : null
        );
        return ResponseEntity.ok(updated);
    }

    @PutMapping("/reorder")
    public ResponseEntity<CareTaskChecklistResponse> reorderSteps(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestBody ReorderStepsPayload payload
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskChecklistResponse response = stepService.reorderSteps(
                currentUser.getUserId(),
                householdId,
                taskId,
                payload != null ? payload.orderedStepIds() : null
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{stepId}/complete")
    public ResponseEntity<CareTaskStepDto> completeStep(
            @PathVariable Long taskId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestBody(required = false) StepActionPayload payload
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskStepDto dto = stepService.completeStep(
                currentUser.getUserId(),
                householdId,
                taskId,
                stepId,
                payload != null ? payload.notes() : null
        );
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/{stepId}/skip")
    public ResponseEntity<CareTaskStepDto> skipStep(
            @PathVariable Long taskId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestBody(required = false) StepActionPayload payload
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskStepDto dto = stepService.skipStep(
                currentUser.getUserId(),
                householdId,
                taskId,
                stepId,
                payload != null ? payload.notes() : null
        );
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/{stepId}/reopen")
    public ResponseEntity<CareTaskStepDto> reopenStep(
            @PathVariable Long taskId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        return ResponseEntity.ok(stepService.reopenStep(currentUser.getUserId(), householdId, taskId, stepId));
    }

    private Long resolveActiveHousehold(CustomUserDetails currentUser, HttpSession session) {
        return activeHouseholdResolver
                .resolveActiveHouseholdId(currentUser.getUserId(), session)
                .orElseThrow(() -> new AccessDeniedHouseholdException(
                        "Bạn chưa thuộc hộ gia đình nào đang hoạt động."
                ));
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessRule(BusinessRuleException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse("BAD_REQUEST", ex.getMessage()));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiErrorResponse("NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler({AccessDeniedHouseholdException.class, AccessDeniedException.class})
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiErrorResponse("FORBIDDEN", ex.getMessage()));
    }

    public record CreateStepPayload(String title, String instructions, Integer estimatedMinutes, Boolean requirePhoto) {
    }

    public record UpdateStepPayload(String title, String instructions, String notes) {
    }

    public record ReorderStepsPayload(List<Long> orderedStepIds) {
    }

    public record StepActionPayload(String notes) {
    }

    public record ApiErrorResponse(String code, String message) {
    }
}
