package com.pawcare.execution.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.service.CarePhotoService;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.util.Optional;

@Controller
public class CarePhotoController {

    private final CarePhotoService carePhotoService;
    private final ActiveOrganizationResolver activeOrganizationResolver;

    public CarePhotoController(
            CarePhotoService carePhotoService,
            ActiveOrganizationResolver activeOrganizationResolver
    ) {
        this.carePhotoService = carePhotoService;
        this.activeOrganizationResolver = activeOrganizationResolver;
    }

    @PostMapping("/shop/execution/{appointmentId}/photos")
    public String uploadPhoto(
            @PathVariable Long appointmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "imageType", defaultValue = "OTHER") CarePhotoType imageType,
            @RequestParam(name = "appointmentTaskId", required = false) Long appointmentTaskId,
            @RequestParam(name = "careStepInstanceId", required = false) Long careStepInstanceId,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (shopOpt.isEmpty() || !shopOpt.get().isPetShop()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Chức năng tải ảnh chỉ khả dụng tại cửa hàng thú cưng.");
            return "redirect:/dashboard";
        }
        try {
            carePhotoService.uploadPhoto(
                    currentUser.getUserId(),
                    shopOpt.get().organizationId(),
                    appointmentId,
                    appointmentTaskId,
                    careStepInstanceId,
                    imageType,
                    file
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã tải lên ảnh chăm sóc (" + imageType.getDisplayName() + ") thành công.");
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/shop/execution/{appointmentId}/photos/{photoId}/delete")
    public String deletePhoto(
            @PathVariable Long appointmentId,
            @PathVariable Long photoId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (shopOpt.isEmpty() || !shopOpt.get().isPetShop()) {
            return "redirect:/dashboard";
        }
        try {
            carePhotoService.deletePhoto(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, photoId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa ảnh chăm sóc.");
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    /**
     * Protected binary endpoint for private care photos.
     * Strictly checks active Pet Shop membership & photo access permission before streaming bytes.
     */
    @GetMapping("/shop/photos/{photoId}/content")
    public ResponseEntity<byte[]> viewProtectedPhoto(
            @PathVariable Long photoId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session
    ) {
        if (currentUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Optional<OrganizationContext> shopOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (shopOpt.isEmpty() || !shopOpt.get().isPetShop()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            CarePhotoService.ProtectedPhotoContent photo = carePhotoService.loadProtectedPhoto(
                    currentUser.getUserId(), shopOpt.get().organizationId(), photoId
            );
            MediaType mediaType = MediaType.parseMediaType(photo.contentType());
            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                    .body(photo.content());
        } catch (ResourceNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (BusinessRuleException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
    }
}
