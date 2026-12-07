package com.pawcare.care.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

@Component
@ConfigurationProperties(prefix = "pawcare.care.schedule")
public class CareScheduleProperties {

    private LocalTime openTime = LocalTime.of(6, 0);
    private LocalTime closeTime = LocalTime.of(22, 0);
    private int slotMinutes = 15;
    private boolean allowOutsideOperatingHours = false;
    private int conflictLookaheadDays = 90;

    public LocalTime getOpenTime() {
        return openTime != null ? openTime : LocalTime.of(6, 0);
    }

    public void setOpenTime(LocalTime openTime) {
        this.openTime = openTime;
    }

    public LocalTime getCloseTime() {
        return closeTime != null ? closeTime : LocalTime.of(22, 0);
    }

    public void setCloseTime(LocalTime closeTime) {
        this.closeTime = closeTime;
    }

    public int getSlotMinutes() {
        return slotMinutes > 0 ? slotMinutes : 15;
    }

    public void setSlotMinutes(int slotMinutes) {
        this.slotMinutes = slotMinutes;
    }

    public boolean isAllowOutsideOperatingHours() {
        return allowOutsideOperatingHours;
    }

    public void setAllowOutsideOperatingHours(boolean allowOutsideOperatingHours) {
        this.allowOutsideOperatingHours = allowOutsideOperatingHours;
    }

    public int getConflictLookaheadDays() {
        return conflictLookaheadDays > 0 ? conflictLookaheadDays : 90;
    }

    public void setConflictLookaheadDays(int conflictLookaheadDays) {
        this.conflictLookaheadDays = conflictLookaheadDays;
    }
}
