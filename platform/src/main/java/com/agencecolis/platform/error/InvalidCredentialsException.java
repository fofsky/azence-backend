package com.agencecolis.platform.error;

public class InvalidCredentialsException extends RuntimeException {

    public static final String MESSAGE = "Email or password is incorrect";

    public InvalidCredentialsException() {
        super(MESSAGE);
    }
}
