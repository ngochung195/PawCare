package com.pawcare.care.controller;

import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.service.CareTaskPhotoService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

@RestController
public class CareTaskPhotoController {

    private final CareTaskPhotoService photoService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public CareTaskPhotoController(
            CareTaskPhotoService photoService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.photoService = photoService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping("/care/api/tasks/{taskId}/photos")
    public ResponseEntity<List<CareTaskPhotoDto>> listPhotos(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        return ResponseEntity.ok(photoService.listPhotosForTask(currentUser.getUserId(), householdId, taskId));
    }

    @PostMapping(value = "/care/api/tasks/{taskId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CareTaskPhotoDto> uploadPhoto(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "imageType", defaultValue = "OTHER") CareTaskPhotoType imageType,
            @RequestParam(name = "stepId", required = false) Long stepId,
            @RequestParam(name = "caption", required = false) String caption,
            @RequestParam("file") MultipartFile file
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskPhotoDto uploaded = photoService.uploadPhoto(
                currentUser.getUserId(),
                householdId,
                taskId,
                imageType,
                stepId,
                caption,
                file
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @DeleteMapping("/care/api/tasks/{taskId}/photos/{photoId}")
    public ResponseEntity<Void> deletePhoto(
            @PathVariable Long taskId,
            @PathVariable Long photoId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        photoService.deletePhoto(currentUser.getUserId(), householdId, taskId, photoId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Protected private photo streaming endpoint.
     * Never exposes filesystem path or allows cross-household photoId guessing.
     */
    @GetMapping("/care/photos/{photoId}/content")
    public ResponseEntity<byte[]> streamProtectedPhoto(
            @PathVariable Long photoId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        Long householdId = resolveActiveHousehold(currentUser, session);
        CareTaskPhotoService.ProtectedPhotoContent photo = photoService.loadProtectedPhoto(
                currentUser.getUserId(), householdId, photoId
        );

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            mediaType = MediaType.parseMediaType(photo.contentType());
        } catch (Exception ignored) {
            // fallback to octet-stream
        }

        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + photo.originalFilename() + "\"")
                .body(photo.content());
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

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse("FILE_TOO_LARGE", "Dung lượng ảnh vượt quá giới hạn tải lên của hệ thống."));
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
