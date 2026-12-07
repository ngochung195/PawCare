package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminPetDetailDto;
import com.pawcare.admin.dto.AdminPetListItemDto;
import com.pawcare.admin.service.AdminPetService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

@Controller
@RequestMapping("/admin/pets")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPetController {

    private final AdminPetService adminPetService;

    public AdminPetController(AdminPetService adminPetService) {
        this.adminPetService = adminPetService;
    }

    @GetMapping
    public String listPets(
            @RequestParam(name = "q", required = false) String keyword,
            @RequestParam(name = "species", required = false) PetSpecies species,
            @RequestParam(name = "householdId", required = false) Long householdId,
            @RequestParam(name = "sort", defaultValue = "id_asc") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model
    ) {
        Page<AdminPetListItemDto> petsPage = adminPetService.searchPets(
                keyword, species, householdId, sort, page, size
        );

        model.addAttribute("pageTitle", "Quản lý thú cưng – PawCare Admin");
        model.addAttribute("petsPage", petsPage);
        model.addAttribute("pets", petsPage.getContent());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("selectedSpecies", species);
        model.addAttribute("selectedHouseholdId", householdId);
        model.addAttribute("selectedSort", sort);
        model.addAttribute("speciesOptions", PetSpecies.values());
        model.addAttribute("genderOptions", PetGender.values());
        model.addAttribute("householdOptions", adminPetService.listHouseholdOptions());
        return "admin/pets";
    }

    @PostMapping("/create")
    public String createPet(
            @RequestParam("householdId") Long householdId,
            @RequestParam("name") String name,
            @RequestParam(name = "species", defaultValue = "DOG") PetSpecies species,
            @RequestParam(name = "breed", required = false) String breed,
            @RequestParam(name = "gender", defaultValue = "UNKNOWN") PetGender gender,
            @RequestParam(name = "weightKg", required = false) BigDecimal weightKg,
            @RequestParam(name = "coatColor", required = false) String coatColor,
            @RequestParam(name = "description", required = false) String description,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var created = adminPetService.createPet(householdId, name, species, breed, gender, weightKg, coatColor, description);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm thú cưng \"" + created.getName() + "\" thành công.");
            return "redirect:/admin/pets/" + created.getId();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/pets";
        }
    }

    @GetMapping("/{id}")
    public String viewPetDetail(
            @PathVariable Long id,
            Model model
    ) {
        AdminPetDetailDto petDetail = adminPetService.getPetDetail(id);
        model.addAttribute("pageTitle", "Chi tiết thú cưng #" + petDetail.id() + " – PawCare Admin");
        model.addAttribute("pet", petDetail);
        model.addAttribute("speciesOptions", PetSpecies.values());
        model.addAttribute("genderOptions", PetGender.values());
        model.addAttribute("statusOptions", PetStatus.values());
        return "admin/pet-detail";
    }

    @PostMapping("/{id}/update")
    public String updatePet(
            @PathVariable Long id,
            @RequestParam("name") String name,
            @RequestParam(name = "species", required = false) PetSpecies species,
            @RequestParam(name = "breed", required = false) String breed,
            @RequestParam(name = "gender", required = false) PetGender gender,
            @RequestParam(name = "weightKg", required = false) BigDecimal weightKg,
            @RequestParam(name = "coatColor", required = false) String coatColor,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "status", required = false) PetStatus status,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminPetService.updatePet(id, name, species, breed, gender, weightKg, coatColor, description, status);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật hồ sơ thú cưng thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/pets/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deletePet(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminPetService.deletePet(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa thú cưng thành công.");
            return "redirect:/admin/pets";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/pets/" + id;
        }
    }
}
