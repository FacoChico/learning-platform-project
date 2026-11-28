package com.facochico.edu.domain.user.exception;

public final class UserRoleConflictException extends RuntimeException {

    public UserRoleConflictException(String message) {
        super(message);
    }
}
