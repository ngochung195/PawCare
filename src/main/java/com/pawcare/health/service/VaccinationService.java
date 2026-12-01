package com.pawcare.health.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.health.dto.VaccinationDto;
import com.pawcare.health.dto.VaccinationForm;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class VaccinationService {

    private final VaccinationRepository vaccinationRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;

    public VaccinationService(
            VaccinationRepository vaccinationRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.vaccinationRepository = vaccinationRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
    }

    public List<VaccinationDto> listVaccinations(Long userId, Long petId, HealthRecordStatus status) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireMemberAllowLocked(userId, pet.getHousehold().getId());

        HealthRecordStatus effectiveStatus = status == null ? HealthRecordStatus.ACTIVE : status;
        return vaccinationRepository.findByPetIdAndStatusWithCreator(petId, effectiveStatus)
                .stream()
                .map(VaccinationDto::from)
                .toList();
    }

    public VaccinationDto getVaccination(Long userId, Long petId, Long vaccinationId) {
        Vaccination vaccination = findVaccinationForPetOrThrow(petId, vaccinationId);
        accessGuard.requireMemberAllowLocked(userId, vaccination.getHousehold().getId());
        return VaccinationDto.from(vaccination);
    }

    @Transactional
    public VaccinationDto createVaccination(Long userId, Long petId, VaccinationForm form) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireActiveMember(userId, pet.getHousehold().getId());
        ensurePetActive(pet);

        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        Vaccination vaccination = new Vaccination();
        vaccination.setHousehold(pet.getHousehold());
        vaccination.setPet(pet);
        applyEditableFields(form, vaccination);
        vaccination.setStatus(HealthRecordStatus.ACTIVE);
        vaccination.setCreatedBy(creator);

        Vaccination saved = vaccinationRepository.save(vaccination);
        return VaccinationDto.from(saved);
    }

    @Transactional
    public VaccinationDto updateVaccination(Long userId, Long petId, Long vaccinationId, VaccinationForm form) {
        Vaccination vaccination = findVaccinationForPetOrThrow(petId, vaccinationId);
        accessGuard.requireActiveMember(userId, vaccination.getHousehold().getId());
        ensurePetActive(vaccination.getPet());

        if (vaccination.getStatus() == HealthRecordStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể chỉnh sửa mũi tiêm đang lưu trữ. Hãy khôi phục trước.");
        }

        applyEditableFields(form, vaccination);
        Vaccination saved = vaccinationRepository.save(vaccination);
        return VaccinationDto.from(saved);
    }

    @Transactional
    public void archiveVaccination(Long userId, Long petId, Long vaccinationId) {
        Vaccination vaccination = findVaccinationForPetOrThrow(petId, vaccinationId);
        accessGuard.requireActiveMember(userId, vaccination.getHousehold().getId());
        ensurePetActive(vaccination.getPet());

        if (vaccination.getStatus() == HealthRecordStatus.ARCHIVED) {
            throw new BusinessRuleException("Lịch sử tiêm phòng này đã được lưu trữ trước đó.");
        }

        vaccination.setStatus(HealthRecordStatus.ARCHIVED);
        vaccination.setArchivedAt(Instant.now());
        vaccinationRepository.save(vaccination);
    }

    @Transactional
    public void restoreVaccination(Long userId, Long petId, Long vaccinationId) {
        Vaccination vaccination = findVaccinationForPetOrThrow(petId, vaccinationId);
        accessGuard.requireActiveMember(userId, vaccination.getHousehold().getId());
        ensurePetActive(vaccination.getPet());

        if (vaccination.getStatus() == HealthRecordStatus.ACTIVE) {
            throw new BusinessRuleException("Lịch sử tiêm phòng này hiện đang hiển thị.");
        }

        vaccination.setStatus(HealthRecordStatus.ACTIVE);
        vaccination.setArchivedAt(null);
        vaccinationRepository.save(vaccination);
    }

    private Pet findPetOrThrow(Long petId) {
        return petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
    }

    private Vaccination findVaccinationForPetOrThrow(Long petId, Long vaccinationId) {
        Vaccination vaccination = vaccinationRepository.findByIdWithDetails(vaccinationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch sử tiêm phòng."));
        if (!vaccination.getPet().getId().equals(petId)) {
            throw new ResourceNotFoundException("Lịch sử tiêm phòng không thuộc thú cưng này.");
        }
        return vaccination;
    }

    private void ensurePetActive(Pet pet) {
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Thú cưng đang ở trạng thái lưu trữ nên không thể cập nhật sổ tiêm phòng.");
        }
    }

    private void applyEditableFields(VaccinationForm form, Vaccination v) {
        v.setVaccineName(form.getVaccineName().trim());
        v.setVaccinatedDate(form.getVaccinatedDate());
        v.setNextDueDate(form.getNextDueDate());
        v.setClinicName(form.getClinicName());
        v.setBatchNumber(form.getBatchNumber());
        v.setSourceType(form.getSourceType());
        v.setNotes(form.getNotes());
    }
}
