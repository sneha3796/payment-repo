package com.payments.wallet.service;

import com.payments.wallet.api.model.Account;
import com.payments.wallet.api.model.Error.CodeEnum;
import com.payments.wallet.api.model.TransferResult;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {
    private static final long MAX_BALANCE = 9_007_199_254_740_991L;
    private final WalletAccountRepository accounts;

    public WalletService(WalletAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    public Account createAccount(String name, String email, String phoneNumber) {
        if (name == null || name.isBlank() || name.length() > 100) {
            throw invalid("Account holder name must contain 1 to 100 characters.");
        }
        String accountId = Long.toString(accounts.nextAccountNumber());
        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        try {
            return snapshot(accounts.saveAndFlush(
                    new WalletAccount(accountId, name.strip(), normalizedEmail, phoneNumber)));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && violation.getConstraintName() != null
                    && violation.getConstraintName().toUpperCase(Locale.ROOT).contains("UK_WALLET_ACCOUNT_EMAIL")) {
                throw new WalletException(HttpStatus.CONFLICT, CodeEnum.EMAIL_ALREADY_EXISTS,
                        "A wallet already exists for this email.");
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public Account getBalance(String id) {
        return snapshot(accounts.findByAccountId(id).orElseThrow(WalletService::missing));
    }

    @Transactional
    public Account deposit(String id, Long amount) {
        validateAmount(amount);
        WalletAccount account = lock(id);
        account.setBalance(creditedBalance(account, amount));
        return snapshot(account);
    }

    @Transactional
    public TransferResult transfer(String fromId, String toId, Long amount) {
        validateAmount(amount);
        if (fromId.equals(toId)) {
            throw new WalletException(HttpStatus.BAD_REQUEST, CodeEnum.SAME_ACCOUNT,
                    "Source and destination accounts must be different.");
        }
        boolean sourceFirst = fromId.compareTo(toId) < 0;
        WalletAccount first = lock(sourceFirst ? fromId : toId);
        WalletAccount second = lock(sourceFirst ? toId : fromId);
        WalletAccount source = sourceFirst ? first : second;
        WalletAccount destination = sourceFirst ? second : first;
        if (source.getBalance() < amount) {
            throw new WalletException(HttpStatus.CONFLICT, CodeEnum.INSUFFICIENT_FUNDS,
                    "The source account has insufficient funds.");
        }
        long destinationBalance = creditedBalance(destination, amount);
        source.setBalance(source.getBalance() - amount);
        destination.setBalance(destinationBalance);
        return new TransferResult(fromId, toId, amount, source.getBalance());
    }

    private WalletAccount lock(String id) {
        return accounts.findForUpdate(id).orElseThrow(WalletService::missing);
    }

    private static Account snapshot(WalletAccount account) {
        return new Account(account.getAccountId(), account.getAccountHolderName(), account.getBalance());
    }

    private static long creditedBalance(WalletAccount account, long amount) {
        if (amount > MAX_BALANCE - account.getBalance()) {
            throw new WalletException(HttpStatus.CONFLICT, CodeEnum.BALANCE_LIMIT_EXCEEDED,
                    "The resulting balance would exceed the supported maximum.");
        }
        return account.getBalance() + amount;
    }

    private static void validateAmount(Long amount) {
        if (amount == null || amount <= 0 || amount > MAX_BALANCE) {
            throw invalid("Amount must be a positive integer within the supported range.");
        }
    }

    private static WalletException invalid(String message) {
        return new WalletException(HttpStatus.BAD_REQUEST, CodeEnum.INVALID_REQUEST, message);
    }

    private static WalletException missing() {
        return new WalletException(HttpStatus.NOT_FOUND, CodeEnum.ACCOUNT_NOT_FOUND,
                "The specified account does not exist.");
    }
}