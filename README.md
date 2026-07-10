<div align="center">

# 🎟️ SeatSure

### Distributed, event-driven movie ticket booking with seats that stay yours

![Java](https://img.shields.io/badge/Java-21-E76F00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-Vite-61DAFB?style=for-the-badge&logo=react&logoColor=151515)
![Kafka](https://img.shields.io/badge/Apache_Kafka-Events-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

[![SeatSure CI](https://github.com/JetyChodipilli/SeatSure_Microservice/actions/workflows/ci.yml/badge.svg)](https://github.com/JetyChodipilli/SeatSure_Microservice/actions/workflows/ci.yml)

<p>
  <img height="46" alt="Java" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/java/java-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="Spring" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/spring/spring-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="React" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/react/react-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="MySQL" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/mysql/mysql-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="Redis" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/redis/redis-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="Apache Kafka" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/apachekafka/apachekafka-original.svg" />
  &nbsp;&nbsp;
  <img height="46" alt="Docker" src="https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons/docker/docker-original.svg" />
</p>

[Quick start](#-quick-start) · [Architecture](#-architecture) · [Working principle](#-working-principle) · [API](#-api-flow) · [Tests](#-test-and-verify)

</div>

---

## ✨ What is inside

- Glassmorphism React interface for registration, login, movie discovery, seat selection, checkout and confirmation.
- Local JWT validation at the gateway and protected services; Auth is never called for access-token validation.
- Redis, pessimistic JPA and optimistic JPA seat-locking strategies selected through configuration.
- Database-enforced idempotency for booking and payment operations.
- Booking-orchestrated payment saga with compensating hold release on failure.
- Transactional outbox, asynchronous Kafka publication, consumer deduplication and dead-letter topics.
- Flyway-owned schemas, health probes, Prometheus metrics, Zipkin tracing and Grafana-ready infrastructure.
- One command Docker Compose environment plus Java 21 and Node CI matrices.

## 🧰 Technology map

| Layer | Technology | Responsibility |
|---|---|---|
| Web client | React, Vite, CSS glassmorphism, Nginx | Customer booking experience |
| Edge | Spring Cloud Gateway, RedisRateLimiter | Routing, CORS, JWT defense, rate limits, correlation ID |
| Identity | Spring Security, JJWT, BCrypt | Registration, login, refresh rotation and logout |
| Services | Java 21, Spring Boot 3.3, JPA, OpenFeign | Catalog, booking and payment business logic |
| Data | MySQL 8.4, Flyway | Independent schemas and versioned migrations |
| Concurrency | Redisson, JPA locks, `@Version` | Single-winner seat acquisition |
| Messaging | Apache Kafka, transactional outbox | Reliable booking/payment events |
| Resilience | Resilience4j | Circuit breaker, retry, rate limiter and bulkhead |
| Operations | Actuator, Prometheus, Zipkin, Grafana | Health, metrics and distributed traces |
| Delivery | Maven, npm, Docker Compose, GitHub Actions | Repeatable build, test and runtime |

## 🏗 Architecture

```mermaid
flowchart TB
    UI["React glass UI<br/>:3001"] --> GW["API Gateway<br/>:8080"]
    GW --> AU["Auth<br/>:8081"]
    GW --> CA["Catalog<br/>:8082"]
    GW --> BO["Booking<br/>:8083"]
    BO --> PA["Payment<br/>:8084"]
    BO --> OB[("Booking outbox")]
    OB --> KF["Kafka<br/>booking-events"]
    PA --> KF2["Kafka<br/>payment-events"]
    KF --> NO["Notification<br/>:8085"]
    KF2 --> NO
    CA --> RD[(Redis cache)]
    BO --> RD
    AU --> AD[(auth_db)]
    CA --> CD[(catalog_db)]
    BO --> BD[(booking_db)]
    PA --> PD[(payment_db)]
```

Every service owns its schema. The shared MySQL container is only a local-development optimization; schema ownership and credentials can be split into independent database instances without changing service code.

## ⚙ Working principle

### Authentication

```mermaid
sequenceDiagram
    participant U as User
    participant G as Gateway
    participant A as Auth
    U->>G: Register or login
    G->>A: /auth request
    A-->>U: Access JWT + refresh JWT
    Note over A: Refresh token stored only as SHA-256 hash
    U->>G: Bearer access JWT
    G->>G: Verify signature and issuer
    G->>B: Forward request
    Note over B: Service validates JWT locally again
```

Access and refresh tokens use different HS256 secrets. Access tokens expire after 15 minutes; refresh tokens expire after seven days and rotate on every refresh.

### Hold and confirm a seat

```mermaid
sequenceDiagram
    participant U as Frontend
    participant B as Booking
    participant R as Lock / DB
    participant P as Payment
    participant O as Outbox
    participant K as Kafka
    U->>B: POST /bookings/hold
    B->>R: Acquire sorted seat locks
    R-->>B: Exactly one active hold
    B-->>U: Hold IDs + 5-minute expiry
    U->>B: POST /bookings/confirm + Idempotency-Key
    B->>B: Atomic INSERT IGNORE claim
    B->>P: Idempotent payment charge
    alt payment succeeds
        B->>O: Confirm holds + booking + event in one transaction
    else payment fails or times out
        B->>O: Expire holds + fail booking + event in one transaction
    end
    O-->>K: Scheduled asynchronous publication
```

The unique `idempotency_key` constraint—not an in-memory pre-check—is the final duplicate-request guard. Events are never published in the HTTP request transaction. If Kafka is down, unpublished outbox rows remain recoverable.

### Notification and dead-letter behavior

Notification consumes `booking-events` and `payment-events` with a stable consumer group. Event IDs are deduplicated. A malformed or repeatedly failing record is retried three times and routed to `<source-topic>.DLT`.

## 🚀 Quick start

### Requirements

- Docker Desktop with Compose v2
- 8 GB free RAM recommended
- Ports `3000`, `3001`, `3306`, `6379`, `8080–8085`, `9090`, `9092`, `9411` available

### Run everything

```bash
docker compose up --build
```

Wait until MySQL is healthy and the service logs show that each application started.

| Application | URL |
|---|---|
| SeatSure frontend | http://localhost:3001 |
| API gateway | http://localhost:8080 |
| Zipkin | http://localhost:9411 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |

Stop and remove local containers with `docker compose down`. Add `-v` only when you intentionally want to delete local database data.

### IntelliJ IDEA

1. Open the root `pom.xml` as a Maven project.
2. Select JDK 21 for Project SDK and Maven Runner.
3. Let IntelliJ import all seven Maven modules.
4. Start infrastructure with Docker Compose.
5. Run any `*Application` class, or use the complete Compose stack.

## 🔌 API flow

All customer calls should use the gateway at `http://localhost:8080`.

| Method | Path | Access | Purpose |
|---|---|---|---|
| POST | `/auth/register` | Public | Create user |
| POST | `/auth/login` | Public | Issue token pair |
| POST | `/auth/refresh` | Public | Rotate refresh token |
| POST | `/auth/logout` | Public | Revoke refresh token |
| GET | `/movies` | Public | List movies |
| GET | `/shows/{id}` | Public | Read show details |
| GET | `/shows/{id}/seats` | Public | Read cached seat map |
| POST | `/bookings/hold` | User JWT | Hold unique seats for five minutes |
| POST | `/bookings/confirm` | User JWT + idempotency key | Run payment saga |
| GET | `/bookings/{id}` | Booking owner | Read booking |
| DELETE | `/bookings/hold/{id}` | Hold owner | Release hold |
| POST | `/payments/charge` | Internal | Idempotent payment simulation |

## 🔐 Configuration

Never reuse or commit production secrets.

| Variable | Used by | Default / example |
|---|---|---|
| `JWT_ACCESS_SECRET` | Gateway, Auth, Catalog, Booking | Different 32+ character secret |
| `JWT_REFRESH_SECRET` | Auth and protected services | Different 32+ character secret |
| `LOCK_STRATEGY` | Booking | `redis`, `pessimistic`, `optimistic` |
| `PAYMENT_MOCK_FAILURE_RATE` | Payment | `0.0` to `1.0` |
| `PAYMENT_MOCK_LATENCY_MS` | Payment | Simulated provider latency |
| `VITE_API_URL` | Frontend build | `http://localhost:8080` |

## ✅ Test and verify

### Backend

```bash
mvn clean test
```

Run one module and everything it depends on:

```bash
mvn -pl booking-service -am test
```

### Frontend

```bash
cd frontend
npm ci
npm test
npm run build
```

### Runtime health

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
curl http://localhost:8083/actuator/health
curl http://localhost:8084/actuator/health
curl http://localhost:8085/actuator/health
```

Run the complete authenticated booking smoke test on a fresh Compose database:

```bash
bash scripts/smoke-test.sh
```

GitHub Actions runs a Java 21 matrix over every Maven module and a separate Node workflow job for frontend tests and the production build.

Run every local build and configuration check together:

```bash
bash scripts/validate-project.sh
```

<details>
<summary><b>Concurrency benchmark</b></summary>

Set `LOCK_STRATEGY`, start Booking, obtain an access token, then run:

```bash
k6 run -e TOKEN="your-access-token" scripts/lock-benchmark.js
```

Twenty workers race for one seat. The expected business outcome is exactly one created hold; all remaining attempts are rejected.

</details>

<details>
<summary><b>Failure recovery exercises</b></summary>

- Stop Kafka during confirmation: booking state commits and the unpublished outbox row is sent after Kafka returns.
- Send an event without `eventId`: Notification retries it, then publishes it to the source DLT.
- Exceed the booking gateway burst: Redis rate limiting returns HTTP 429.
- Retry confirmation with the same idempotency key: the existing booking is returned without a second payment.

</details>

## 📁 Repository layout

```text
seatsure/
├── common-lib/
├── api-gateway/
├── auth-service/
├── catalog-service/
├── booking-service/
├── payment-service/
├── notification-service/
├── frontend/
├── infra/
├── scripts/
├── docker-compose.yml
└── .github/workflows/ci.yml
```

## 📜 License

This project is provided as a reference implementation. Add the license appropriate for your organization before public distribution.
