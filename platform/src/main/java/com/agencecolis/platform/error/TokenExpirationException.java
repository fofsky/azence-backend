package com.agencecolis.platform.error;

public class TokenExpirationException extends RuntimeException {

    public TokenExpirationException() {
        super("Token has expired");
    }
}
