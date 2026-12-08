package com.payments.wallet.service;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(name = "wallet_accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_wallet_account_email", columnNames = "email"))
public class WalletAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_id", nullable = false, length = 12, updatable = false)
    private String accountId;

    @Column(nullable = false, length = 100)
    private String accountHolderName;

    // Existing wallets may have been created before email was required.
    @Column(length = 254)
    private String email;

    @Column(length = 16)
    private String phoneNumber;

    @Column(nullable = false)
    private long balance;

    protected WalletAccount() {
    }

    WalletAccount(String accountId, String accountHolderName, String email, String phoneNumber) {
        this.accountId = accountId;
        this.accountHolderName = accountHolderName;
        this.email = email;
        this.phoneNumber = phoneNumber;
    }

    String getAccountId() {
        return accountId;
    }

    String getAccountHolderName() {
        return accountHolderName;
    }

    long getBalance() {
        return balance;
    }

    void setBalance(long balance) {
        this.balance = balance;
    }
}