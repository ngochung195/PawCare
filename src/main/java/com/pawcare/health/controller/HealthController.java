package com.pawcare.health.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.health.dto.HealthOverviewDto;
import com.pawcare.health.dto.HealthRecordDto;
import com.pawcare.health.dto.HealthRecordForm;
import com.pawcare.health.dto.VaccinationDto;
import com.pawcare.health.dto.VaccinationForm;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.service.HealthRecordService;
import com.pawcare.health.service.HealthTimelineService;
import com.pawcare.health.service.VaccinationService;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/pets/{petId}/health")
public class HealthController {

    private final PetService petService;
    private final HealthRecordService healthRecordService;
    private final VaccinationService vaccinationService;
    private final HealthTimelineService healthTimelineService;

    public HealthController(
            PetService petService,
            HealthRecordService healthRecordService,
            VaccinationService vaccinationService,
            HealthTimelineService healthTimelineService
    ) {
        this.petService = petService;
        this.healthRecordService = healthRecordService;
        this.vaccinationService = vaccinationService;
        this.healthTimelineService = healthTimelineService;
    }

    @GetMapping
    public String overview(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        HealthOverviewDto overview = healthTimelineService.getHealthOverview(currentUser.getUserId(), petId);

        model.addAttribute("pageTitle", "Sức khỏe " + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("overview", overview);
        model.addAttribute("activeHealthTab", "overview");
        return "health/overview";
    }

    @GetMapping("/records")
    public String listRecords(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "status", defaultValue = "ACTIVE") HealthRecordStatus status,
            @RequestParam(name = "type", required = false) HealthRecordType type,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "q", required = false) String keyword,
            Model model
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        List<HealthRecordDto> records = healthRecordService.searchRecords(
                currentUser.getUserId(), petId, status, type, fromDate, toDate, keyword
        );

        model.addAttribute("pageTitle", "Hồ sơ sức khỏe " + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("records", records);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedType", type);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("recordTypeOptions", HealthRecordType.values());
        model.addAttribute("activeHealthTab", "records");
        return "health/records";
    }

    @GetMapping("/records/new")
    public String showCreateRecordForm(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        if (pet.isArchived()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Thú cưng đang ở trạng thái lưu trữ nên không thể thêm hồ sơ sức khỏe mới."
            );
            return "redirect:/pets/" + petId + "/health/records";
        }

        HealthRecordForm form = new HealthRecordForm();
        form.setVisitDate(LocalDate.now());

        populateRecordFormModel(model, pet, form, false, null);
        return "health/record-form";
    }

    @PostMapping("/records")
    public String createRecord(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("recordForm") HealthRecordForm recordForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);

        if (bindingResult.hasErrors()) {
            populateRecordFormModel(model, pet, recordForm, false, null);
            return "health/record-form";
        }

        try {
            HealthRecordDto created = healthRecordService.createRecord(currentUser.getUserId(), petId, recordForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm hồ sơ sức khỏe thành công.");
            return "redirect:/pets/" + petId + "/health/records/" + created.id();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/pets/" + petId + "/health/records";
        }
    }

    @GetMapping("/records/{recordId}")
    public String viewRecordDetail(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        HealthRecordDto record = healthRecordService.getRecordDetail(currentUser.getUserId(), petId, recordId);

        model.addAttribute("pageTitle", record.title() + " – Sức khỏe " + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("record", record);
        model.addAttribute("activeHealthTab", "records");
        return "health/record-detail";
    }

    @GetMapping("/records/{recordId}/edit")
    public String showEditRecordForm(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        HealthRecordDto record = healthRecordService.getRecordDetail(currentUser.getUserId(), petId, recordId);

        if (pet.isArchived() || record.isArchived()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Không thể chỉnh sửa hồ sơ đang ở trạng thái lưu trữ."
            );
            return "redirect:/pets/" + petId + "/health/records/" + recordId;
        }

        populateRecordFormModel(model, pet, record.toForm(), true, recordId);
        return "health/record-form";
    }

    @PostMapping("/records/{recordId}/edit")
    public String updateRecord(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("recordForm") HealthRecordForm recordForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        healthRecordService.getRecordDetail(currentUser.getUserId(), petId, recordId);

        if (bindingResult.hasErrors()) {
            populateRecordFormModel(model, pet, recordForm, true, recordId);
            return "health/record-form";
        }

        try {
            healthRecordService.updateRecord(currentUser.getUserId(), petId, recordId, recordForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật hồ sơ sức khỏe thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/records/" + recordId;
    }

    @PostMapping("/records/{recordId}/archive")
    public String archiveRecord(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            healthRecordService.archiveRecord(currentUser.getUserId(), petId, recordId);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã lưu trữ hồ sơ sức khỏe. Dữ liệu lịch sử vẫn được giữ nguyên."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/records/" + recordId;
    }

    @PostMapping("/records/{recordId}/restore")
    public String restoreRecord(
            @PathVariable Long petId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            healthRecordService.restoreRecord(currentUser.getUserId(), petId, recordId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khôi phục hồ sơ sức khỏe.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/records/" + recordId;
    }

    // ==================== VACCINATIONS ====================

    @GetMapping("/vaccinations")
    public String listVaccinations(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "status", defaultValue = "ACTIVE") HealthRecordStatus status,
            Model model
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        List<VaccinationDto> vaccinations = vaccinationService.listVaccinations(
                currentUser.getUserId(), petId, status
        );

        model.addAttribute("pageTitle", "Sổ tiêm phòng " + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("vaccinations", vaccinations);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("activeHealthTab", "vaccinations");
        return "health/vaccinations";
    }

    @GetMapping("/vaccinations/new")
    public String showCreateVaccinationForm(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        if (pet.isArchived()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Thú cưng đang ở trạng thái lưu trữ nên không thể thêm mũi tiêm mới."
            );
            return "redirect:/pets/" + petId + "/health/vaccinations";
        }

        VaccinationForm form = new VaccinationForm();
        form.setVaccinatedDate(LocalDate.now());

        populateVaccinationFormModel(model, pet, form, false, null);
        return "health/vaccination-form";
    }

    @PostMapping("/vaccinations")
    public String createVaccination(
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("vaccinationForm") VaccinationForm vaccinationForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);

        if (bindingResult.hasErrors()) {
            populateVaccinationFormModel(model, pet, vaccinationForm, false, null);
            return "health/vaccination-form";
        }

        try {
            vaccinationService.createVaccination(currentUser.getUserId(), petId, vaccinationForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm lịch sử tiêm phòng thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/vaccinations";
    }

    @GetMapping("/vaccinations/{vaccinationId}/edit")
    public String showEditVaccinationForm(
            @PathVariable Long petId,
            @PathVariable Long vaccinationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        VaccinationDto vaccination = vaccinationService.getVaccination(currentUser.getUserId(), petId, vaccinationId);

        if (pet.isArchived() || vaccination.isArchived()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Không thể chỉnh sửa mũi tiêm đang ở trạng thái lưu trữ."
            );
            return "redirect:/pets/" + petId + "/health/vaccinations";
        }

        populateVaccinationFormModel(model, pet, vaccination.toForm(), true, vaccinationId);
        return "health/vaccination-form";
    }

    @PostMapping("/vaccinations/{vaccinationId}/edit")
    public String updateVaccination(
            @PathVariable Long petId,
            @PathVariable Long vaccinationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("vaccinationForm") VaccinationForm vaccinationForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        PetDetailDto pet = petService.getPetDetail(currentUser.getUserId(), petId);
        vaccinationService.getVaccination(currentUser.getUserId(), petId, vaccinationId);

        if (bindingResult.hasErrors()) {
            populateVaccinationFormModel(model, pet, vaccinationForm, true, vaccinationId);
            return "health/vaccination-form";
        }

        try {
            vaccinationService.updateVaccination(currentUser.getUserId(), petId, vaccinationId, vaccinationForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật lịch sử tiêm phòng thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/vaccinations";
    }

    @PostMapping("/vaccinations/{vaccinationId}/archive")
    public String archiveVaccination(
            @PathVariable Long petId,
            @PathVariable Long vaccinationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            vaccinationService.archiveVaccination(currentUser.getUserId(), petId, vaccinationId);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã lưu trữ lịch sử tiêm phòng. Dữ liệu cũ vẫn được bảo toàn."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/vaccinations";
    }

    @PostMapping("/vaccinations/{vaccinationId}/restore")
    public String restoreVaccination(
            @PathVariable Long petId,
            @PathVariable Long vaccinationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            vaccinationService.restoreVaccination(currentUser.getUserId(), petId, vaccinationId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khôi phục lịch sử tiêm phòng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/pets/" + petId + "/health/vaccinations";
    }

    private void populateRecordFormModel(
            Model model,
            PetDetailDto pet,
            HealthRecordForm form,
            boolean isEdit,
            Long recordId
    ) {
        model.addAttribute("pageTitle", (isEdit ? "Chỉnh sửa hồ sơ sức khỏe – " : "Thêm hồ sơ sức khỏe – ") + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("recordForm", form);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("recordId", recordId);
        model.addAttribute("recordTypeOptions", HealthRecordType.values());
        model.addAttribute("sourceTypeOptions", HealthSourceType.values());
        model.addAttribute("activeHealthTab", "records");
    }

    private void populateVaccinationFormModel(
            Model model,
            PetDetailDto pet,
            VaccinationForm form,
            boolean isEdit,
            Long vaccinationId
    ) {
        model.addAttribute("pageTitle", (isEdit ? "Chỉnh sửa mũi tiêm – " : "Thêm mũi tiêm phòng – ") + pet.name() + " – PawCare");
        model.addAttribute("pet", pet);
        model.addAttribute("vaccinationForm", form);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("vaccinationId", vaccinationId);
        model.addAttribute("sourceTypeOptions", HealthSourceType.values());
        model.addAttribute("activeHealthTab", "vaccinations");
    }
}
