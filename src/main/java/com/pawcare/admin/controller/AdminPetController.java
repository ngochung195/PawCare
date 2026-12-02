package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminPetDetailDto;
import com.pawcare.admin.dto.AdminPetListItemDto;
import com.pawcare.admin.service.AdminPetService;
import com.pawcare.pet.entity.PetSpecies;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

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
        model.addAttribute("householdOptions", adminPetService.listHouseholdOptions());
        return "admin/pets";
    }

    @GetMapping("/{id}")
    public String viewPetDetail(
            @PathVariable Long id,
            Model model
    ) {
        AdminPetDetailDto petDetail = adminPetService.getPetDetail(id);
        model.addAttribute("pageTitle", "Chi tiết thú cưng #" + petDetail.id() + " – PawCare Admin");
        model.addAttribute("pet", petDetail);
        return "admin/pet-detail";
    }
}
