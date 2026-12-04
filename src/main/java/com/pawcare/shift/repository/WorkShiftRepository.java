package com.pawcare.shift.repository;

import com.pawcare.shift.entity.WorkShift;
import com.pawcare.shift.entity.WorkShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WorkShiftRepository extends JpaRepository<WorkShift, Long> {

    List<WorkShift> findByOrganizationIdOrderByStartTimeAscNameAsc(Long organizationId);

    List<WorkShift> findByOrganizationIdAndStatusOrderByStartTimeAscNameAsc(Long organizationId, WorkShiftStatus status);

    Optional<WorkShift> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndNameIgnoreCase(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(Long organizationId, String name, Long id);
}
