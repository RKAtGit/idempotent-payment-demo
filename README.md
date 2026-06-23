# Idempotent Payment Demo

A Spring Boot 3.3 and Java 21 demonstration of why payment APIs need
idempotency, how an idempotency key prevents duplicate charges, and how the
behavior can be observed through application metrics.

## Problem statement

Distributed systems cannot guarantee that every response reaches its caller.
A payment can be successfully created while its HTTP response is lost because
of a timeout, network interruption, proxy failure, or client disconnect. From
the client's perspective, the result is unknown, so retrying is reasonable.

Without idempotency, the retry is treated as a new request and can create a
second charge. With idempotency, the server associates an
`Idempotency-Key` with a fingerprint of the request. A matching retry returns
the original response without creating another payment.

This project demonstrates both behaviors:

- `non_idempotent`: every request creates a new payment.
- `idempotent`: the first request creates a payment; matching retries return
  the stored response.
- Reusing an idempotency key for a different payload returns `409 Conflict`.

## Architecture

```mermaid
flowchart TD
    Client["Client"] --> PaymentService["Payment Service"]
    PaymentService --> IdempotencyStore["Idempotency Store (H2)"]
    IdempotencyStore --> PaymentStore["Payment Store (H2)"]
```

The service calculates a SHA-256 request fingerprint from:

- `accountId`
- `amount`
- `currency`
- `merchantId`

The idempotency store records the key, fingerprint, payment ID, serialized
response, and creation time. The payment store contains the actual payment
records.

## Non-idempotent failure flow

```mermaid
flowchart TD
    Request["Payment Request"] --> Charge1["Charge Created"]
    Charge1 --> Lost["Response Lost"]
    Lost --> Retry["Client Retry"]
    Retry --> Charge2["Second Charge Created"]
```

The server cannot distinguish the retry from a new request. Both calls return
`201 Created` and have different `paymentId` values.

## Idempotent recovery flow

```mermaid
flowchart TD
    Request["Payment Request + Idempotency Key"] --> Check["Fingerprint Checked"]
    Check --> Created["Payment Created Once"]
    Created --> Stored["Response Stored"]
    Stored --> Retry["Client Retry"]
    Retry --> Original["Original Response Returned"]
```

On a matching retry, the server returns `200 OK`, preserves the original
`paymentId`, and sets `duplicate` to `true`.

## Running the demo

Requirements:

- Java 21
- Maven 3.9 or later

Build and test:

```text
mvn clean test
```

Start the application:

```text
mvn spring-boot:run
```

The API runs at `http://localhost:8080`. Actuator health and metrics are
available at:

- `GET /actuator/health`
- `GET /actuator/metrics`

### API reference

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/payments` | Create a payment using the non-idempotent baseline |
| `POST` | `/payments/mode?mode=non_idempotent` | Explicitly create a non-idempotent payment |
| `POST` | `/payments/mode?mode=idempotent` | Create or retry an idempotent payment |
| `GET` | `/payments/mode` | List the default and supported processing modes |
| `GET` | `/payments/{paymentId}` | Retrieve a payment |
| `GET` | `/payments/status` | View demo counters and stored-record counts |
| `POST` | `/payments/reset` | Clear payments, idempotency records, and counters |
| `GET` | `/actuator/health` | Check application health |
| `GET` | `/actuator/metrics` | List available Micrometer metrics |

Example request body:

```json
{
  "accountId": "account-1001",
  "amount": 49.99,
  "currency": "USD",
  "merchantId": "merchant-2001"
}
```

## PowerShell examples

Define the request body:

```powershell
$body = @{
    accountId  = "account-1001"
    amount     = 49.99
    currency   = "USD"
    merchantId = "merchant-2001"
} | ConvertTo-Json
```

Create two payments in non-idempotent mode:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/payments/mode?mode=non_idempotent" `
  -ContentType "application/json" `
  -Body $body

Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/payments/mode?mode=non_idempotent" `
  -ContentType "application/json" `
  -Body $body
```

Create a payment and safely retry it:

```powershell
$headers = @{ "Idempotency-Key" = "payment-demo-001" }

Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/payments/mode?mode=idempotent" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $body

Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/payments/mode?mode=idempotent" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $body
```

Use the default non-idempotent endpoint:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/payments" `
  -ContentType "application/json" `
  -Body $body
```

Reuse the key with a different payload to produce a conflict:

```powershell
$changedBody = @{
    accountId  = "account-1001"
    amount     = 99.99
    currency   = "USD"
    merchantId = "merchant-2001"
} | ConvertTo-Json

Invoke-WebRequest `
  -Method Post `
  -Uri "http://localhost:8080/payments/mode?mode=idempotent" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $changedBody `
  -SkipHttpErrorCheck
```

Inspect the demo:

```powershell
Invoke-RestMethod "http://localhost:8080/payments/mode"
Invoke-RestMethod "http://localhost:8080/payments/status"
Invoke-RestMethod "http://localhost:8080/actuator/health"
Invoke-RestMethod "http://localhost:8080/actuator/metrics"
```

Retrieve a payment:

```powershell
$paymentId = "<payment-id-from-a-response>"
Invoke-RestMethod "http://localhost:8080/payments/$paymentId"
```

Reset stored demo data and counters:

```powershell
Invoke-RestMethod -Method Post "http://localhost:8080/payments/reset"
```

## Git Bash examples

Define the request body:

```bash
BODY='{
  "accountId": "account-1001",
  "amount": 49.99,
  "currency": "USD",
  "merchantId": "merchant-2001"
}'
```

Create two payments in non-idempotent mode:

```bash
curl -i -X POST \
  'http://localhost:8080/payments/mode?mode=non_idempotent' \
  -H 'Content-Type: application/json' \
  -d "$BODY"

curl -i -X POST \
  'http://localhost:8080/payments/mode?mode=non_idempotent' \
  -H 'Content-Type: application/json' \
  -d "$BODY"
```

Create a payment and safely retry it:

```bash
curl -i -X POST \
  'http://localhost:8080/payments/mode?mode=idempotent' \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: payment-demo-001' \
  -d "$BODY"

curl -i -X POST \
  'http://localhost:8080/payments/mode?mode=idempotent' \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: payment-demo-001' \
  -d "$BODY"
```

Use the default non-idempotent endpoint:

```bash
curl -i -X POST \
  'http://localhost:8080/payments' \
  -H 'Content-Type: application/json' \
  -d "$BODY"
```

Reuse the key with a different payload:

```bash
curl -i -X POST \
  'http://localhost:8080/payments/mode?mode=idempotent' \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: payment-demo-001' \
  -d '{
    "accountId": "account-1001",
    "amount": 99.99,
    "currency": "USD",
    "merchantId": "merchant-2001"
  }'
```

Inspect and reset the demo:

```bash
curl -s 'http://localhost:8080/payments/mode'
curl -s 'http://localhost:8080/payments/status'
curl -s 'http://localhost:8080/actuator/health'
curl -s 'http://localhost:8080/actuator/metrics'
curl -s -X POST 'http://localhost:8080/payments/reset'
```

Retrieve a payment:

```bash
curl -s 'http://localhost:8080/payments/<payment-id-from-a-response>'
```

## Expected outputs

The first idempotent request returns `201 Created`:

```json
{
  "paymentId": "a9eb737c-7520-464b-a767-f87e67c2dc08",
  "accountId": "account-1001",
  "amount": 49.99,
  "currency": "USD",
  "merchantId": "merchant-2001",
  "status": "COMPLETED",
  "createdAt": "2026-06-22T15:30:00Z",
  "duplicate": false
}
```

A matching retry returns `200 OK`, the same `paymentId`, and:

```json
{
  "duplicate": true
}
```

The abbreviated JSON above highlights the changed field; the actual response
contains the complete original payment response.

The same key with a different payload returns `409 Conflict`:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Idempotency-Key has already been used with a different request payload"
}
```

Invalid input or a missing idempotency key returns `400 Bad Request`.

Health remains available and reports:

```json
{
  "status": "UP"
}
```

After a duplicate has been prevented, `/payments/status` includes values
similar to:

```json
{
  "totalRequests": 2,
  "totalPaymentsCreated": 1,
  "duplicatesPrevented": 1,
  "idempotencyConflicts": 0
}
```

IDs, timestamps, and cumulative metric values vary between runs.

## Metrics reference

| Status field | Micrometer metric | Meaning |
|---|---|---|
| `totalRequests` | `payments.total.requests` | All payment processing attempts |
| `totalPaymentsCreated` | `payments.total.created` | Payment records actually created |
| `duplicatesPrevented` | `payments.duplicates.prevented` | Matching retries served without another charge |
| `idempotencyConflicts` | `payments.idempotency.conflicts` | Keys reused with a different request fingerprint |

Metric names can be listed at `GET /actuator/metrics`. A specific metric can
be inspected with, for example:

```text
GET /actuator/metrics/payments.duplicates.prevented
```

## Key engineering lessons

1. A successful operation and a successfully delivered response are separate
   events. Clients need a safe way to retry an uncertain result.
2. An idempotency key identifies an operation, not merely a user or account.
   Clients should generate a unique key for each intended payment.
3. The request fingerprint prevents one key from silently representing two
   different payment instructions.
4. The payment and its idempotency record should be stored atomically. A
   partial commit can create a charge that a retry cannot recognize.
5. The original response should be stored and replayed. Reconstructing it
   later can expose callers to changed data or behavior.
6. Duplicate prevention and conflicts need observable metrics. Idempotency is
   an operational reliability feature, not only an API convention.
7. Database uniqueness is still required for concurrency safety. Two
   simultaneous first requests must not both claim the same key.
8. Production systems need an explicit key-retention policy based on retry
   windows, audit requirements, privacy obligations, and storage cost.

## Disclaimer

This project is an educational demonstration, not a production payment
system. It does not process real funds and does not include authentication,
authorization, PCI DSS controls, encryption key management, fraud detection,
ledger reconciliation, distributed locking, multi-region consistency,
production-grade retries, or a complete idempotency-record retention policy.

Do not use it to handle real payment data without an independent security,
reliability, compliance, and architecture review.
