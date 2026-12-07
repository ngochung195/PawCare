package com.pawcare.care;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.entity.CareTaskStepStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.repository.CareTaskStepRepository;
import com.pawcare.common.storage.StorageProvider;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CareTaskStepsAndPhotosMigrationTest {

    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareLogRepository careLogRepository;
    @Autowired
    private CareTaskStepRepository stepRepository;
    @Autowired
    private CareTaskPhotoRepository photoRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void persistsCareTaskStepsPhotosAndCareLogLinkageWithHouseholdIsolation() {
        User owner = new User();
        owner.setEmail("v29-owner@test.local");
        owner.setPasswordHash(passwordEncoder.encode("Password123!"));
        owner.setFullName("Chủ Hộ V29");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.saveAndFlush(owner);

        Household hh1 = new Household();
        hh1.setName("Nhà V29 Số 1");
        hh1.setCreatedBy(owner);
        hh1.setStatus(HouseholdStatus.ACTIVE);
        hh1 = householdRepository.saveAndFlush(hh1);

        Household hh2 = new Household();
        hh2.setName("Nhà V29 Số 2");
        hh2.setCreatedBy(owner);
        hh2.setStatus(HouseholdStatus.ACTIVE);
        hh2 = householdRepository.saveAndFlush(hh2);

        Pet pet = new Pet();
        pet.setHousehold(hh1);
        pet.setName("Mochi");
        pet.setSpecies(PetSpecies.CAT);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.saveAndFlush(pet);

        LocalDate occDate = LocalDate.of(2026, 12, 24);
        CareTask task = new CareTask();
        task.setHousehold(hh1);
        task.setPet(pet);
        task.setTitle("Tắm thú cưng");
        task.setTaskType(CareTaskType.BATHING);
        task.setPriority(TaskPriority.MEDIUM);
        task.setRecurrenceType(RecurrenceType.NONE);
        task.setRecurrenceInterval(1);
        task.setStartDate(occDate);
        task.setNextOccurrenceDate(occDate);
        task.setScheduledTime(LocalTime.of(10, 0));
        task.setDurationMinutes(45);
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(owner);

        CareTaskItem item = new CareTaskItem();
        item.setItemNameSnapshot("Tắm thú cưng");
        item.setTaskTypeSnapshot(CareTaskType.BATHING);
        item.setDurationMinutesSnapshot(45);
        item.setSortOrder(1);
        task.replaceItems(List.of(item));
        task = careTaskRepository.saveAndFlush(task);

        CareLog log = new CareLog();
        log.setHousehold(hh1);
        log.setCareTask(task);
        log.setPet(pet);
        log.setOccurrenceDate(occDate);
        log.setTaskTitleSnapshot(task.getTitle());
        log.setTaskTypeSnapshot(task.getTaskType());
        log.setStatus(CareTaskStatus.COMPLETED);
        log.setPerformedBy(owner);
        log.setPerformedAt(Instant.now());
        log.setStepsSummarySnapshot("Hoàn thành 1/2 bước, bỏ qua 1 bước");
        log = careLogRepository.saveAndFlush(log);

        CareTaskStep step1 = new CareTaskStep();
        step1.setHousehold(hh1);
        step1.setCareTask(task);
        step1.setCareTaskItem(task.getItems().get(0));
        step1.setCareLog(log);
        step1.setOccurrenceDate(occDate);
        step1.setStepOrder(1);
        step1.setItemNameSnapshot("Tắm thú cưng");
        step1.setTitleSnapshot("Làm ướt lông bằng nước ấm");
        step1.setInstructionsSnapshot("Kiểm tra nhiệt độ nước khoảng 37 độ C.");
        step1.setEstimatedMinutesSnapshot(10);
        step1.setRequirePhotoSnapshot(true);
        step1.setAdHoc(false);
        step1.setStatus(CareTaskStepStatus.COMPLETED);
        step1.setPerformedBy(owner);
        step1.setPerformedAt(Instant.now());
        step1.setNotes("Bé hợp tác tốt");
        step1 = stepRepository.saveAndFlush(step1);

        CareTaskStep step2 = new CareTaskStep();
        step2.setHousehold(hh1);
        step2.setCareTask(task);
        step2.setCareLog(log);
        step2.setOccurrenceDate(occDate);
        step2.setStepOrder(2);
        step2.setTitleSnapshot("Gỡ rối vùng đuôi (phát sinh)");
        step2.setAdHoc(true);
        step2.setStatus(CareTaskStepStatus.SKIPPED);
        step2.setPerformedBy(owner);
        step2.setPerformedAt(Instant.now());
        stepRepository.saveAndFlush(step2);

        CareTaskPhoto beforePhoto = new CareTaskPhoto();
        beforePhoto.setHousehold(hh1);
        beforePhoto.setCareTask(task);
        beforePhoto.setCareTaskStep(step1);
        beforePhoto.setCareLog(log);
        beforePhoto.setPet(pet);
        beforePhoto.setOccurrenceDate(occDate);
        beforePhoto.setImageType(CareTaskPhotoType.BEFORE);
        beforePhoto.setStorageProvider(StorageProvider.LOCAL);
        beforePhoto.setObjectKey("household/1/tasks/1/before.png");
        beforePhoto.setOriginalFilename("before.png");
        beforePhoto.setContentType("image/png");
        beforePhoto.setFileSize(2048L);
        beforePhoto.setCaption("Trước khi tắm");
        beforePhoto.setUploadedBy(owner);
        beforePhoto = photoRepository.saveAndFlush(beforePhoto);

        CareTaskPhoto afterPhoto = new CareTaskPhoto();
        afterPhoto.setHousehold(hh1);
        afterPhoto.setCareTask(task);
        afterPhoto.setCareLog(log);
        afterPhoto.setPet(pet);
        afterPhoto.setOccurrenceDate(occDate);
        afterPhoto.setImageType(CareTaskPhotoType.AFTER);
        afterPhoto.setStorageProvider(StorageProvider.LOCAL);
        afterPhoto.setObjectKey("household/1/tasks/1/after.png");
        afterPhoto.setOriginalFilename("after.png");
        afterPhoto.setContentType("image/png");
        afterPhoto.setFileSize(3072L);
        afterPhoto.setUploadedBy(owner);
        photoRepository.saveAndFlush(afterPhoto);

        List<CareTaskStep> loadedSteps = stepRepository.findByTaskAndOccurrenceDate(task.getId(), occDate);
        assertThat(loadedSteps).hasSize(2);
        assertThat(loadedSteps.get(0).getStatus()).isEqualTo(CareTaskStepStatus.COMPLETED);
        assertThat(loadedSteps.get(0).isAdHoc()).isFalse();
        assertThat(loadedSteps.get(1).getStatus()).isEqualTo(CareTaskStepStatus.SKIPPED);
        assertThat(loadedSteps.get(1).isAdHoc()).isTrue();

        List<CareTaskStep> byLogSteps = stepRepository.findByCareLogIdIn(List.of(log.getId()));
        assertThat(byLogSteps).hasSize(2);

        List<CareTaskPhoto> byLogPhotos = photoRepository.findByCareLogIdIn(List.of(log.getId()));
        assertThat(byLogPhotos).hasSize(2);
        assertThat(byLogPhotos).extracting(CareTaskPhoto::getImageType)
                .containsExactly(CareTaskPhotoType.BEFORE, CareTaskPhotoType.AFTER);

        // Cross-household photo isolation check
        assertThat(photoRepository.findByIdAndHouseholdId(beforePhoto.getId(), hh1.getId())).isPresent();
        assertThat(photoRepository.findByIdAndHouseholdId(beforePhoto.getId(), hh2.getId())).isEmpty();
        assertThat(stepRepository.findByIdAndHouseholdId(step1.getId(), hh2.getId())).isEmpty();
    }
}
