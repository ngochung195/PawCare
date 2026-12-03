package com.pawcare.common.exception;

import org.springframework.security.access.AccessDeniedException;

public class AccessDeniedOrganizationException extends AccessDeniedException {

    public AccessDeniedOrganizationException(String message) {
        super(message);
    }
}
