# PayFlow — Running Locally

You should run PayFlow on your own laptop. Reading the code is not
enough for an interview — you need to start it, break it, and watch it
recover. This guide is the exact path.

## 1. Prerequisites (one-time install)

| Tool | Version | Check command |
|---|---|---|
| JDK | 21 (17+ works) | `java -version` |
| Maven | 3.9+ (or use the included `./mvnw` wrapper) | `mvn -version` |
| Docker Desktop | any recent version | `docker --version` |
| Git | any recent version | `git --version` |

Notes:
- Docker Desktop must be **running** (whale icon in the tray/menu bar)
  before you start the infrastructure.
- On Windows, use Git Bash or PowerShell; commands below work in both,
  except `./mvnw` becomes `.\mvnw.cmd` in PowerShell.

## 2. Get the code

```bash
git clone https://github.com/Rakshitranjansingh/payflow.git
cd payflow
```

To get later updates: `git pull`

## 3. Start the infrastructure

PostgreSQL, Redis, and Kafka run in Docker — nothing to install by hand:

```bash
docker compose up -d
docker compose ps        # all services should show "healthy" / "running"
```

## 4. Run the application

```bash
./mvnw spring-boot:run
```

Wait for `Started PayFlowApplication` in the logs. The API is then at
`http://localhost:8080`.

## 5. Try it

Create a payment (note the `Idempotency-Key` header):

```bash
curl -i -X POST http://localhost:8080/payments \
  -H "Content-Type: application/json" \
  -H "X-Api-Key: dev-key" \
  -H "Idempotency-Key: test-001" \
  -d '{"customerId":"cust-1","subscriptionId":"sub-1","amount":499.00,"currency":"INR"}'
```

Send the **exact same request again** — you should get the same payment
back, not a second charge. That is idempotency, live.

## 6. Stop everything

```bash
# Ctrl+C stops the app, then:
docker compose down      # stops Postgres/Redis/Kafka, keeps data
docker compose down -v   # also deletes the data volumes (fresh start)
```

## Troubleshooting

| Problem | Likely cause / fix |
|---|---|
| `port is already allocated` | Something else uses 5432/6379/9092/8080. Stop it, or change the port in `docker-compose.yml`. |
| App fails to connect to Kafka/Postgres | Infra not up yet — run `docker compose ps` and wait for healthy. |
| `java: command not found` | JDK not installed or not on PATH. Install JDK 21 (Temurin recommended). |
| Docker commands hang | Docker Desktop is not running. Start it first. |
| Tests fail on first run | Testcontainers needs Docker running too. |

## What "running it yourself" should include

For interview readiness, don't just start it once. In order:
1. Create a payment, then repeat the same request (idempotency).
2. Stop the simulated gateway / make it fail, watch retries back off.
3. Kill the app mid-processing, restart it, watch recovery.
4. Read the logs and the `payments` / `payment_events` tables after each.
