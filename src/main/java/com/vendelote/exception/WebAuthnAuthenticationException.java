package com.vendelote.exception;


public class WebAuthnAuthenticationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public WebAuthnAuthenticationException(String mensaje) {
        super(mensaje);
    }
}
