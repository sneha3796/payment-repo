package com.payments.wallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.wallet.api.model.TransferRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:wallet_test")
@AutoConfigureMockMvc
@TestExecutionListeners(DependencyInjectionTestExecutionListener.class)
class WalletApplicationTests {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void transferUpdatesBothBalances() throws Exception {
        String source = createFundedAccount(10_000);
        String destination = createFundedAccount(2_000);

        transfer(source, destination, 2_500).andExpect(status().isOk())
                .andExpect(jsonPath("$.fromBalance").value(7_500))
                .andExpect(jsonPath("$.toBalance").doesNotHaveJsonPath());

        expectBalance(source, 7_500);
        expectBalance(destination, 4_500);
    }

    @Test
    void refusedTransferLeavesBothBalancesUnchanged() throws Exception {
        String source = createFundedAccount(10_000);
        String destination = createFundedAccount(2_000);

        transfer(source, destination, 12_500).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        expectBalance(source, 10_000);
        expectBalance(destination, 2_000);
    }

    @Test
    void refusesSecondWalletForSameEmailRegardlessOfCase() throws Exception {
        createAccount("ananya@example.com").andExpect(status().isCreated());
        createAccount("ANANYA@example.com").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
    }

    @Test
    void refusesAccountWithoutPhoneNumber() throws Exception {
        mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountHolderName":"Ananya Sharma","email":"missing-phone@example.com"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void migratesLegacyPrimaryKeyToUuidAndPreservesBalance() {
        SingleConnectionDataSource database = new SingleConnectionDataSource(
                "jdbc:h2:mem:wallet_migration", "sa", "", true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(database);
            jdbc.execute("""
                    CREATE TABLE wallet_accounts (
                        id VARCHAR(12) PRIMARY KEY,
                        account_holder_name VARCHAR(100) NOT NULL,
                        balance BIGINT NOT NULL
                    )
                    """);
            jdbc.update("INSERT INTO wallet_accounts VALUES (?, ?, ?)", "000000000042", "Ananya Sharma", 7500);
            ResourceDatabasePopulator schema = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"));
            schema.execute(database);

            UUID id = UUID.fromString("00000000-0000-4000-8000-000000000042");
            String accountId = jdbc.queryForObject(
                    "SELECT account_id FROM wallet_accounts WHERE id = ?", String.class, id);
            assertThat(accountId).matches("[1-9][0-9]{11}");

            schema.execute(database);
            assertThat(jdbc.queryForObject(
                    "SELECT account_id FROM wallet_accounts WHERE id = ?", String.class, id))
                    .isEqualTo(accountId);
            assertThat(jdbc.queryForObject("SELECT balance FROM wallet_accounts WHERE account_id = ?",
                    Long.class, accountId)).isEqualTo(7500L);
        } finally {
            database.destroy();
        }
    }

    @Test
    void retriesDepositOnceAndRejectsChangedAmount() throws Exception {
        String account = createFundedAccount(1_000);
        String key = "deposit-retry";
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/accounts/{id}/deposits", account).contentType(MediaType.APPLICATION_JSON)
                            .header("Idempotency-Key", key).content("{\"amount\":500}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balance").value(1_500));
        }
        mvc.perform(post("/accounts/{id}/deposits", account).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", key).content("{\"amount\":501}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        expectBalance(account, 1_500);
    }

    @Test
    void retriesTransferWithOriginalResponseAfterBalanceChanges() throws Exception {
        String source = createFundedAccount(10_000);
        String destination = createFundedAccount(2_000);
        String body = json.writeValueAsString(new TransferRequest(source, destination, 2_500L));
        String original = mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "transfer-retry").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        transfer(source, destination, 500).andExpect(status().isOk());

        String replay = mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "transfer-retry").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(replay)).isEqualTo(json.readTree(original));
        expectBalance(source, 7_000);
        expectBalance(destination, 5_000);
    }

    private ResultActions createAccount(String email) throws Exception {
        return mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"accountHolderName":"Ananya Sharma","email":"%s","phoneNumber":"+919876543210"}
                        """.formatted(email)));
    }

    private String createFundedAccount(int amount) throws Exception {
        String account = createAccount(UUID.randomUUID() + "@example.com")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountHolderName").value("Ananya Sharma"))
                .andExpect(jsonPath("$.balance").value(0))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(account).get("accountId").asText();
        assertThat(id).matches("[1-9][0-9]{11}");
        mvc.perform(post("/accounts/{id}/deposits", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":" + amount + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(amount));
        return id;
    }

    private ResultActions transfer(String source, String destination, long amount) throws Exception {
        return mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new TransferRequest(source, destination, amount))));
    }

    private void expectBalance(String id, int amount) throws Exception {
        mvc.perform(get("/accounts/{id}/balance", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(amount));
    }
}