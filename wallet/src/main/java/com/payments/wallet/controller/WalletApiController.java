package com.payments.wallet.controller;

import com.payments.wallet.api.AccountsApi;
import com.payments.wallet.api.TransfersApi;
import com.payments.wallet.api.model.Account;
import com.payments.wallet.api.model.CreateAccountRequest;
import com.payments.wallet.api.model.DepositRequest;
import com.payments.wallet.api.model.Error;
import com.payments.wallet.api.model.TransferRequest;
import com.payments.wallet.api.model.TransferResult;
import com.payments.wallet.service.WalletException;
import com.payments.wallet.service.WalletService;
import com.payments.wallet.service.WalletIdempotency;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestController
public class WalletApiController implements AccountsApi, TransfersApi {
    private final WalletService wallet;

    private final WalletIdempotency idempotency;

    public WalletApiController(WalletService wallet, WalletIdempotency idempotency) {
        this.wallet = wallet;
        this.idempotency = idempotency;
    }

    @Override
    public ResponseEntity<Account> createAccount(CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(wallet.createAccount(request.getAccountHolderName(), request.getEmail(), request.getPhoneNumber()));
    }

    @Override
    public ResponseEntity<Account> deposit(String accountId, DepositRequest request, String idempotencyKey) {
        Long amount = request.getAmount();
        return ResponseEntity.ok(idempotency.execute(idempotencyKey,
                "deposit:" + accountId + ":" + amount, Account.class,
                () -> wallet.deposit(accountId, amount)));
    }

    @Override
    public ResponseEntity<Account> getBalance(String accountId) {
        return ResponseEntity.ok(wallet.getBalance(accountId));
    }

    @Override
    public ResponseEntity<TransferResult> transfer(TransferRequest request, String idempotencyKey) {
        String from = request.getFromAccountId();
        String to = request.getToAccountId();
        Long amount = request.getAmount();
        return ResponseEntity.ok(idempotency.execute(idempotencyKey,
                "transfer:" + from + ":" + to + ":" + amount, TransferResult.class,
                () -> wallet.transfer(from, to, amount)));
    }

    @ExceptionHandler(WalletException.class)
    public ResponseEntity<Error> walletError(WalletException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(new Error(exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HandlerMethodValidationException.class,
            HttpMessageNotReadableException.class, jakarta.validation.ConstraintViolationException.class})
    public ResponseEntity<Error> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new Error(Error.CodeEnum.INVALID_REQUEST, "Request does not match the wallet API contract."));
    }
}