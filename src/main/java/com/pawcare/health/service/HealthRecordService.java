package com.pawcare.health.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.health.dto.HealthRecordDto;
import com.pawcare.health.dto.HealthRecordForm;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class HealthRecordService {

    private final HealthRecordRepository healthRecordRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;

    public HealthRecordService(
            HealthRecordRepository healthRecordRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.healthRecordRepository = healthRecordRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
    }

    public List<HealthRecordDto> searchRecords(
            Long userId,
            Long petId,
            HealthRecordStatus status,
            HealthRecordType recordType,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword
    ) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireMemberAllowLocked(userId, pet.getHousehold().getId());

        HealthRecordStatus effectiveStatus = status == null ? HealthRecordStatus.ACTIVE : status;
        String effectiveKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        return healthRecordRepository
                .searchRecords(petId, effectiveStatus, recordType, fromDate, toDate, effectiveKeyword)
                .stream()
                .map(HealthRecordDto::from)
                .toList();
    }

    public HealthRecordDto getRecordDetail(Long userId, Long petId, Long recordId) {
        HealthRecord record = findRecordForPetOrThrow(petId, recordId);
        accessGuard.requireMemberAllowLocked(userId, record.getHousehold().getId());
        return HealthRecordDto.from(record);
    }

    @Transactional
    public HealthRecordDto createRecord(Long userId, Long petId, HealthRecordForm form) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireActiveMember(userId, pet.getHousehold().getId());
        ensurePetActive(pet);

        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        HealthRecord record = new HealthRecord();
        record.setHousehold(pet.getHousehold());
        record.setPet(pet);
        applyEditableFields(form, record);
        record.setRecordedAt(Instant.now());
        record.setStatus(HealthRecordStatus.ACTIVE);
        record.setCreatedBy(creator);

        HealthRecord saved = healthRecordRepository.save(record);
        return HealthRecordDto.from(saved);
    }

    @Transactional
    public HealthRecordDto updateRecord(Long userId, Long petId, Long recordId, HealthRecordForm form) {
        HealthRecord record = findRecordForPetOrThrow(petId, recordId);
        accessGuard.requireActiveMember(userId, record.getHousehold().getId());
        ensurePetActive(record.getPet());

        if (record.getStatus() == HealthRecordStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể chỉnh sửa hồ sơ sức khỏe đang lưu trữ. Hãy khôi phục trước.");
        }

        // Preserve original recordedAt and createdBy audit history
        applyEditableFields(form, record);
        HealthRecord saved = healthRecordRepository.save(record);
        return HealthRecordDto.from(saved);
    }

    @Transactional
    public void archiveRecord(Long userId, Long petId, Long recordId) {
        HealthRecord record = findRecordForPetOrThrow(petId, recordId);
        accessGuard.requireActiveMember(userId, record.getHousehold().getId());
        ensurePetActive(record.getPet());

        if (record.getStatus() == HealthRecordStatus.ARCHIVED) {
            throw new BusinessRuleException("Hồ sơ sức khỏe này đã được lưu trữ trước đó.");
        }

        record.setStatus(HealthRecordStatus.ARCHIVED);
        record.setArchivedAt(Instant.now());
        healthRecordRepository.save(record);
    }

    @Transactional
    public void restoreRecord(Long userId, Long petId, Long recordId) {
        HealthRecord record = findRecordForPetOrThrow(petId, recordId);
        accessGuard.requireActiveMember(userId, record.getHousehold().getId());
        ensurePetActive(record.getPet());

        if (record.getStatus() == HealthRecordStatus.ACTIVE) {
            throw new BusinessRuleException("Hồ sơ sức khỏe này hiện đang hiển thị.");
        }

        record.setStatus(HealthRecordStatus.ACTIVE);
        record.setArchivedAt(null);
        healthRecordRepository.save(record);
    }

    private Pet findPetOrThrow(Long petId) {
        return petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
    }

    private HealthRecord findRecordForPetOrThrow(Long petId, Long recordId) {
        HealthRecord record = healthRecordRepository.findByIdWithDetails(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ sức khỏe."));
        if (!record.getPet().getId().equals(petId)) {
            throw new ResourceNotFoundException("Hồ sơ sức khỏe không thuộc thú cưng này.");
        }
        return record;
    }

    private void ensurePetActive(Pet pet) {
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Thú cưng đang ở trạng thái lưu trữ nên không thể cập nhật hồ sơ sức khỏe.");
        }
    }

    private void applyEditableFields(HealthRecordForm form, HealthRecord record) {
        record.setRecordType(form.getRecordType());
        record.setTitle(form.getTitle().trim());
        record.setDescription(form.getDescription().trim());
        record.setSourceType(form.getSourceType());
        record.setSourceName(form.getSourceName());
        record.setVisitDate(form.getVisitDate());
        record.setFollowUpDate(form.getFollowUpDate());
    }
}
