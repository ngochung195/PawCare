package com.pawcare.pet.controller;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.storage.LocalFileStorageService;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/pets")
public class PetController {

    private final PetService petService;
    private final HouseholdService householdService;
    private final ActiveHouseholdResolver activeHouseholdResolver;
    private final LocalFileStorageService fileStorageService;

    public PetController(
            PetService petService,
            HouseholdService householdService,
            ActiveHouseholdResolver activeHouseholdResolver,
            LocalFileStorageService fileStorageService
    ) {
        this.petService = petService;
        this.householdService = householdService;
        this.activeHouseholdResolver = activeHouseholdResolver;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public String listPets(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "status", defaultValue = "ACTIVE") PetStatus status,
            @RequestParam(name = "species", required = false) PetSpecies species,
            @RequestParam(name = "q", required = false) String keyword,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> activeHouseholdIdOpt = activeHouseholdResolver.resolveActiveHouseholdId(
                currentUser.getUserId(), session
        );
        if (activeHouseholdIdOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi quản lý thú cưng."
            );
            return "redirect:/households";
        }

        Long activeHouseholdId = activeHouseholdIdOpt.get();
        List<PetSummaryDto> pets = petService.listPets(
                currentUser.getUserId(), activeHouseholdId, status, species, keyword
        );
        boolean isOwner = petService.isHouseholdOwner(currentUser.getUserId(), activeHouseholdId);
        List<HouseholdSummaryDto> households = householdService.listMyHouseholds(currentUser.getUserId());
        String activeHouseholdName = households.stream()
                .filter(h -> h.id().equals(activeHouseholdId))
                .map(HouseholdSummaryDto::name)
                .findFirst()
                .orElse("Hộ gia đình");

        model.addAttribute("pageTitle", "Danh sách thú cưng – PawCare");
        model.addAttribute("pets", pets);
        model.addAttribute("activeHouseholdId", activeHouseholdId);
        model.addAttribute("activeHouseholdName", activeHouseholdName);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedSpecies", species);
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("speciesOptions", PetSpecies.values());
        return "pet/list";
    }

    @GetMapping("/new")
    public String showCreateForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> activeHouseholdIdOpt = activeHouseholdResolver.resolveActiveHouseholdId(
                currentUser.getUserId(), session
        );
        if (activeHouseholdIdOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi thêm thú cưng."
            );
            return "redirect:/households";
        }

        petService.requireOwnerForHousehold(currentUser.getUserId(), activeHouseholdIdOpt.get());

        populateFormOptions(model);
        model.addAttribute("pageTitle", "Thêm thú cưng mới – PawCare");
        model.addAttribute("petForm", new PetForm());
        model.addAttribute("isEdit", false);
        return "pet/form";
    }

    @PostMapping
    public String createPet(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("petForm") PetForm petForm,
            BindingResult bindingResult,
            @RequestParam(name = "avatarFile", required = false) MultipartFile avatarFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> activeHouseholdIdOpt = activeHouseholdResolver.resolveActiveHouseholdId(
                currentUser.getUserId(), session
        );
        if (activeHouseholdIdOpt.isEmpty()) {
            throw new AccessDeniedHouseholdException("Bạn chưa thuộc hộ gia đình nào đang hoạt động.");
        }

        Long activeHouseholdId = activeHouseholdIdOpt.get();
        petService.requireOwnerForHousehold(currentUser.getUserId(), activeHouseholdId);

        handleAvatarUpload(avatarFile, petForm, bindingResult);

        if (bindingResult.hasErrors()) {
            populateFormOptions(model);
            model.addAttribute("pageTitle", "Thêm thú cưng mới – PawCare");
            model.addAttribute("isEdit", false);
            return "pet/form";
        }

        PetDetailDto created = petService.createPet(currentUser.getUserId(), activeHouseholdId, petForm);
        redirectAttributes.addFlashAttribute("successMessage", "Thêm hồ sơ thú cưng thành công.");
        return "redirect:/pets/" + created.id();
    }

    @GetMapping("/{id}")
    public String viewPetDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), id);
        model.addAttribute("pageTitle", pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        return "pet/detail";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), id);
        if (!pet.canManage()) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền chỉnh sửa hồ sơ thú cưng.");
        }
        if (pet.isArchived()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Hồ sơ đang ở trạng thái lưu trữ. Hãy khôi phục trước khi chỉnh sửa."
            );
            return "redirect:/pets/" + id;
        }

        populateFormOptions(model);
        model.addAttribute("pageTitle", "Chỉnh sửa " + pet.name() + " – PawCare");
        model.addAttribute("petForm", pet.toForm());
        model.addAttribute("petId", id);
        model.addAttribute("isEdit", true);
        return "pet/form";
    }

    @PostMapping("/{id}/edit")
    public String updatePet(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("petForm") PetForm petForm,
            BindingResult bindingResult,
            @RequestParam(name = "avatarFile", required = false) MultipartFile avatarFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto existing = petService.getPetDetail(currentUser.getUserId(), id);
        if (!existing.canManage()) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền chỉnh sửa hồ sơ thú cưng.");
        }

        handleAvatarUpload(avatarFile, petForm, bindingResult);

        if (bindingResult.hasErrors()) {
            populateFormOptions(model);
            model.addAttribute("pageTitle", "Chỉnh sửa " + existing.name() + " – PawCare");
            model.addAttribute("petId", id);
            model.addAttribute("isEdit", true);
            return "pet/form";
        }

        try {
            petService.updatePet(currentUser.getUserId(), id, petForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật hồ sơ thú cưng thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + id;
    }

    @PostMapping("/{id}/archive")
    public String archivePet(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            petService.archivePet(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu trữ hồ sơ thú cưng. Lịch sử cũ vẫn được giữ nguyên.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + id;
    }

    @PostMapping("/{id}/restore")
    public String restorePet(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            petService.restorePet(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khôi phục hồ sơ thú cưng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + id;
    }

    private void handleAvatarUpload(MultipartFile avatarFile, PetForm petForm, BindingResult bindingResult) {
        if (avatarFile != null && !avatarFile.isEmpty()) {
            try {
                String storedUrl = fileStorageService.storeImage(avatarFile, "pets");
                petForm.setAvatarUrl(storedUrl);
            } catch (BusinessRuleException ex) {
                bindingResult.rejectValue("avatarUrl", "invalid.petAvatar", ex.getMessage());
            }
        }
    }

    private void populateFormOptions(Model model) {
        model.addAttribute("speciesOptions", PetSpecies.values());
        model.addAttribute("genderOptions", PetGender.values());
    }
}
