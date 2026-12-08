# Wallet API

A Spring Boot wallet service for creating accounts, depositing money, transferring money, and checking balances. It stores account data in a file-backed H2 database.

## Prerequisites

- Java 17 JDK
- Maven on your PATH, or the Maven wrapper included in the project

## Run on Windows

Open PowerShell in the project folder containing `pom.xml`. Check that Maven is using Java 17, then start the app.

```powershell
mvn -v
mvn spring-boot:run
```

If `mvn` is unavailable, use the wrapper.

```powershell
.\mvnw.cmd -v
.\mvnw.cmd spring-boot:run
```

If the wrapper reports a `JAVA_HOME` error, set `JAVA_HOME` to your Java 17 installation directory. For the JDK used in this project:

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\openjdk-17.0.2"
.\mvnw.cmd spring-boot:run
```

The app listens at `http://localhost:8080`. Keep that terminal open while using Postman. Press **Ctrl+C** to stop the app.

## Try the API in Postman

Use `http://localhost:8080` as the base URL. For POST requests, select **Body → raw → JSON**.

| Method | Path | Example body |
|---|---|---|
| POST | `/accounts` | `{"accountHolderName":"Ananya Sharma","email":"ananya@example.com","phoneNumber":"+919876543210"}` |
| POST | `/accounts/{accountId}/deposits` | `{"amount":10000}` |
| POST | `/transfers` | `{"fromAccountId":"100000000000","toAccountId":"100000000001","amount":2500}` |
| GET | `/accounts/{accountId}/balance` | No body |

Create two accounts with different emails to try a transfer. Use the 12-digit `accountId` values returned by your actual responses. Amounts are integers in minor currency units. An overdrawn transfer returns `409 INSUFFICIENT_FUNDS`.

To retry a deposit or transfer safely, send an `Idempotency-Key` header and reuse the same key and body on the retry. Use a fresh key for each new payment or deposit.

## View the H2 database

Open the [H2 console](http://localhost:8080/h2-console) while the app is running.

| Field | Value |
|---|---|
| JDBC URL | `jdbc:h2:file:./data/wallet` |
| User name | `sa` |
| Password | Leave blank |

The database file is `data/wallet.mv.db` when you launch from the project root.

## Run tests

From the project root, run `mvn test` or `.\mvnw.cmd test`. The tests start their own Spring context and use in-memory H2, so the running app and its database are independent of the test run.

Otherwise, after setting up the application, you can run it by clicking on the Play button in IDE for WalletApplication and WalletApplicationTest :) :) 