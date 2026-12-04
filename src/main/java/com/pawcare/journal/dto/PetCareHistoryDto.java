package com.pawcare.journal.dto;

import java.util.List;

public record PetCareHistoryDto(
        Long petId,
        String petName,
        String petSpeciesName,
        String petBreed,
        Long customerId,
        String customerName,
        String customerPhone,
        int totalVisits,
        int completedVisits,
        List<CareJournalEntrySummaryDto> entries
) {
}
