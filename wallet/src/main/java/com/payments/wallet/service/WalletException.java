package com.payments.wallet.service;

import com.payments.wallet.api.model.Error.CodeEnum;
import org.springframework.http.HttpStatus;

public class WalletException extends RuntimeException {
    private final HttpStatus status;
    private final CodeEnum code;

    WalletException(HttpStatus status, CodeEnum code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public CodeEnum getCode() {
        return code;
    }
}