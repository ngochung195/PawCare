package com.pawcare.common.exception;

import org.springframework.security.access.AccessDeniedException;

public class AccessDeniedHouseholdException extends AccessDeniedException {

    public AccessDeniedHouseholdException(String message) {
        super(message);
    }
}
