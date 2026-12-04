package com.pawcare.appointment.repository;

import com.pawcare.appointment.entity.AppointmentTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentTaskRepository extends JpaRepository<AppointmentTask, Long> {

    boolean existsByCatalogId(Long catalogId);
}
