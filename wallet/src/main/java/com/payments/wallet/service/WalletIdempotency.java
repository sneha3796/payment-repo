package com.payments.wallet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.wallet.api.model.Error.CodeEnum;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletIdempotency {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public WalletIdempotency(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public <T> T execute(String key, String request, Class<T> responseType, Supplier<T> operation) {
        if (key == null) {
            return operation.get();
        }

        // Lock before checking the key so overlapping retries cannot both execute.
        jdbc.queryForObject("SELECT id FROM wallet_idempotency_lock WHERE id = 1 FOR UPDATE", Integer.class);
        List<SavedResponse> saved = jdbc.query(
                "SELECT request_data, response_body FROM wallet_idempotency WHERE request_key = ?",
                (row, index) -> new SavedResponse(row.getString(1), row.getString(2)), key);
        try {
            if (!saved.isEmpty()) {
                SavedResponse previous = saved.get(0);
                if (!request.equals(previous.request())) {
                    throw new WalletException(HttpStatus.CONFLICT, CodeEnum.IDEMPOTENCY_KEY_REUSED,
                            "This idempotency key was already used for a different request.");
                }
                return json.readValue(previous.body(), responseType);
            }
            T result = operation.get();
            jdbc.update("INSERT INTO wallet_idempotency (request_key, request_data, response_body) VALUES (?, ?, ?)",
                    key, request, json.writeValueAsString(result));
            return result;
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not process the saved wallet response.", exception);
        }
    }

    private record SavedResponse(String request, String body) {
    }
}