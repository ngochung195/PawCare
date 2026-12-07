package com.pawcare.care.controller;

import com.pawcare.care.dto.HouseholdJournalDetailDto;
import com.pawcare.care.dto.HouseholdJournalEntryDto;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.service.CareLogService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/care/api")
public class CareJournalApiController {

    private final CareLogService careLogService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public CareJournalApiController(
            CareLogService careLogService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.careLogService = careLogService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping("/logs")
    public ResponseEntity<List<HouseholdJournalEntryDto>> listJournalLogs(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "petId", required = false) Long petId,
            @RequestParam(name = "status", required = false) CareTaskStatus status,
            @RequestParam(name = "performedById", required = false) Long performedById,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "onlyWithPhotos", defaultValue = "false") boolean onlyWithPhotos
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        List<HouseholdJournalEntryDto> entries = careLogService.searchJournalEntries(
                currentUser.getUserId(),
                householdId,
                petId,
                status,
                performedById,
                fromDate,
                toDate,
                keyword,
                onlyWithPhotos
        );
        return ResponseEntity.ok(entries);
    }

    @GetMapping("/logs/{logId}")
    public ResponseEntity<HouseholdJournalDetailDto> getJournalDetail(
            @PathVariable Long logId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        return ResponseEntity.ok(careLogService.getJournalDetail(currentUser.getUserId(), householdId, logId));
    }

    @GetMapping("/pets/{petId}/logs")
    public ResponseEntity<List<HouseholdJournalEntryDto>> listPetJournalLogs(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        return ResponseEntity.ok(careLogService.listJournalEntriesForPet(currentUser.getUserId(), householdId, petId));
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

    public record ApiErrorResponse(String code, String message) {
    }
}
