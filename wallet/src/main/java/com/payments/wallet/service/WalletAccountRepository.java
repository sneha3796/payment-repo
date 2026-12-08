package com.payments.wallet.service;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {
    @Query(value = "SELECT NEXT VALUE FOR wallet_public_account_number", nativeQuery = true)
    long nextAccountNumber();

    Optional<WalletAccount> findByAccountId(String accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from WalletAccount account where account.accountId = :accountId")
    Optional<WalletAccount> findForUpdate(@Param("accountId") String accountId);
}