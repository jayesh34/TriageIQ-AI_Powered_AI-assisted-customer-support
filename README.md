# TriageIQ

TriageIQ is a multi-workspace support platform for teams that need to organize
customer requests, prioritize urgent issues, and prepare useful replies. It
combines a support dashboard with AI-assisted ticket triage and a workspace
knowledge base.

Customers continue to contact the company through its usual channels. TriageIQ
works behind the scenes: a configured integration forwards requests into the
company's workspace, where support staff and the ticket pipeline can process
them.

> **Integration status:** TriageIQ provides signed, provider-neutral email and
> CRM webhook endpoints. It does not currently include vendor-specific
> connectors or mailbox polling. A provider or adapter must forward normalized
> requests to those endpoints.

## What it does

- Lets companies create a workspace and customers join an existing workspace.
- Accepts tickets through the dashboard or a signed email/CRM webhook.
- Masks detected personal information before sending ticket text to an AI model.
- Classifies and prioritizes requests, then routes them to the support queue.
- Lets workspace Admins upload PDF or Markdown support documents for AI search.
- Produces reply drafts from relevant workspace information.
- Queues email acknowledgements and approved replies when SMTP is configured.
- Supports optional automatic replies for eligible tickets; Agents remain
  responsible for live order, refund, shipment, and product-status questions.

## How a ticket is handled

1. A customer submits a ticket in the dashboard, or a connected provider sends
   one to the workspace's signed webhook.
2. TriageIQ stores the ticket, protects its original data, and queues it for
   processing. With SMTP enabled, a receipt email is queued for the customer.
3. The AI classifies the masked request. Deterministic rules set priority and
   determine whether it needs a person.
4. TriageIQ searches the current workspace's knowledge base. A reply draft is
   generated only when the issue is eligible, confidence is high enough, and a
   relevant knowledge match is available.
5. By default, an Agent reviews and approves the draft before email delivery.
   Optional automatic delivery is controlled by
   `TRIAGEIQ_AI_AUTO_REPLY_ENABLED`.

The pipeline runs asynchronously. A ticket can appear in the dashboard before
triage has finished. Requests asking for live order, refund, delivery, or
product status are routed to an Agent rather than answered with a guess.

## AI in this project

The AI is used for classification and drafting, not as the source of truth for
company records:

- **Classification:** estimates category, sentiment, urgency, confidence, and
  whether a request looks like a standard issue.
- **Prioritization and routing:** application rules combine that result with
  ticket content to select a priority and queue.
- **Knowledge search:** pgvector searches documents belonging to the same
  workspace. Other workspaces' documents are not included.
- **Reply drafting:** the model can use matching knowledge and read-only,
  tenant/customer-scoped context tools. The output is checked for personal
  information before it is saved.

Automatic email replies are **off by default**. When enabled, they still require
SMTP, an eligible standard issue, sufficient classifier confidence, and a
relevant knowledge match. Status requests are held for an Agent. Order and
refund context tools query data stored in TriageIQ; there is no built-in
connection that synchronizes live status from Amazon or another external
commerce system.

The supplied Docker Compose setup uses Ollama for chat and embeddings. Other
Spring AI chat providers can be configured for a non-Compose deployment. Review
your organization's data policy before sending even masked ticket text to a
hosted model provider.

## Roles

| Role | Access |
|---|---|
| `CLIENT` | Submit tickets and view only tickets they created. |
| `AGENT` | View workspace tickets, prepare replies, and approve replies for delivery. |
| `LEAD` | View tickets and assign them to workspace teams or Agents. |
| `ADMIN` | Manage workspace Agents and Leads, upload knowledge, configure intake integrations, and submit tickets. |
| `AUDITOR` | Read permitted workspace ticket data and access the Prometheus endpoint. |

Company signup creates a workspace and its first `ADMIN` only after email
verification. Customer signup can only create a `CLIENT` inside an existing,
active workspace. The signup form suggests workspaces by company name or slug
after two characters are entered; the server verifies the selected slug again.
Admins can invite `AGENT` and `LEAD` users. Invitations, verification, and
password recovery require SMTP.

## Email and CRM intake

An Admin can create one incoming-email integration and one CRM integration per
workspace. The generated signing secret is encrypted in the database and shown
once. Send the external provider's events to the displayed endpoint using the
normalized JSON format below.

| Source | Endpoint |
|---|---|
| Email | `POST /api/integrations/{workspaceSlug}/email` |
| CRM | `POST /api/integrations/{workspaceSlug}/crm` |

Every request must include:

- `X-TriageIQ-Timestamp`: Unix time in seconds. Requests outside the five-minute
  window are rejected.
- `X-TriageIQ-Event-Id`: a unique event identifier.
- `X-TriageIQ-Signature`: HMAC-SHA256 hex digest of
  `timestamp + "." + eventId + "." + exactRawRequestBody`, keyed with the
  integration secret.

Email payload:

```json
{
  "messageId": "provider-message-4821",
  "from": "customer@example.com",
  "subject": "Refund has not arrived",
  "text": "I cancelled order ORD-4821 eight business days ago.",
  "customerRef": "ORD-4821"
}
```

CRM payload:

```json
{
  "externalTicketId": "CRM-10482",
  "customerEmail": "customer@example.com",
  "customerRef": "ORD-4821",
  "subject": "Refund has not arrived",
  "description": "I cancelled order ORD-4821 eight business days ago."
}
```

The email `messageId` and CRM `externalTicketId` prevent duplicate tickets when
providers retry an event. Webhook requests are limited to 64 KB. Email
attachments are not accepted by these endpoints; normalize the message text
before forwarding it.

The webhook contract is provider-neutral. Connecting an actual mailbox or CRM
requires provider-side configuration or an adapter to perform event forwarding,
normalization, and signing. The project does not include an Amazon, Salesforce,
HubSpot, SES, Gmail, or Outlook adapter.

## Email delivery

SMTP is disabled by default. When enabled, TriageIQ uses a durable outbox to
retry customer acknowledgements and reply delivery after transient errors.
`TRIAGEIQ_SMTP_FROM` is currently a single application-wide sender address; the
dashboard does not configure a separate verified sender for each workspace.
Production deployments should use a verified sender domain and configure its
mail authentication records.

SMS and WhatsApp delivery are not implemented.

## Knowledge documents

Workspace Admins can upload PDF or Markdown files from the dashboard or through
`POST /api/knowledge/docs`. TriageIQ extracts text, redacts detected personal
information, stores the document for its workspace, and indexes it for search.

- Maximum upload size: 10 MB.
- Supported formats: text-based PDF and Markdown.
- Scanned/image-only PDFs need OCR before upload; OCR is not included.
- PDF files are knowledge sources, not ticket attachments. Ticket attachments
  are not currently supported.

## Technology

- Java 21 and Spring Boot 3.4.5
- Spring Security with JWT authentication and method-level authorization
- PostgreSQL 16 with pgvector; Flyway-managed schema migrations
- Spring AI for chat, embeddings, and model tool calls
- Ollama for the default Docker Compose model setup
- PDFBox for PDF text extraction
- Static HTML, CSS, and JavaScript for the browser dashboard
- Maven, JUnit, Mockito, WireMock, and Testcontainers

## Run with Docker Compose

### Requirements

- Docker Desktop with Docker Compose and BuildKit support
- Java 21 and Maven 3.9+ for local builds and tests
- An Ollama container connected to the Compose network for AI processing

### Configure the environment

Copy the example file and replace the placeholder values:

```powershell
Copy-Item .env.example .env
```

Before sharing or deploying the app, set:

- `TRIAGEIQ_DATABASE_PASSWORD` to a strong database password.
- `TRIAGEIQ_JWT_SECRET` to at least 32 random bytes.
- `TRIAGEIQ_AES_GCM_KEY` to a 32-byte key (64 hex characters or Base64).

Keep the AES key backed up and stable. Existing ticket subjects, customer
references, and approved reply text depend on it; losing the key makes those
encrypted originals unreadable. Never commit `.env` or real credentials.

### Start PostgreSQL and Ollama

Start PostgreSQL first to create the Compose network:

```powershell
docker compose up -d postgres
```

Connect an existing Ollama container to that network (replace the container
name if necessary), then download the configured models:

```powershell
docker network connect --alias ollama triageiq_default <ollama-container-name>
docker exec <ollama-container-name> ollama pull llama3.2:1b
docker exec <ollama-container-name> ollama pull nomic-embed-text
```

The app expects Ollama at `http://ollama:11434` inside Docker. Model downloads
are needed once. Configure the Ollama container to restart with Docker:

```powershell
docker update --restart unless-stopped <ollama-container-name>
```

### Start the app

```powershell
docker compose up -d --build app
```

Flyway applies database migrations during application startup. The dashboard is
available at <http://localhost:8080/>. PostgreSQL is published on host port
`5433`; the app connects to port `5432` on the internal Compose network.

To enable outbound email, configure `TRIAGEIQ_SMTP_ENABLED`, `TRIAGEIQ_SMTP_HOST`,
`TRIAGEIQ_SMTP_PORT`, `TRIAGEIQ_SMTP_FROM`, and the SMTP credentials in `.env`.
To enable eligible AI replies, also set
`TRIAGEIQ_AI_AUTO_REPLY_ENABLED=true`. Automatic replies remain subject to the
eligibility rules above. Set `TRIAGEIQ_PUBLIC_BASE_URL` to the external HTTPS
origin before using verification and password-recovery links outside localhost.

## Configuration

| Variable | Purpose | Default |
|---|---|---|
| `TRIAGEIQ_DATABASE_USERNAME` / `TRIAGEIQ_DATABASE_PASSWORD` | PostgreSQL credentials | Required |
| `TRIAGEIQ_POSTGRES_DB` | Compose PostgreSQL database name | `triageiq` |
| `TRIAGEIQ_DATABASE_URL` | JDBC URL for a host-run app | `jdbc:postgresql://localhost:5432/triageiq` in `application.yml`; `.env.example` uses port `5433` |
| `TRIAGEIQ_JWT_SECRET` | HS256 token signing key (minimum 32 UTF-8 bytes) | Required |
| `TRIAGEIQ_AES_GCM_KEY` | Data encryption key (32 bytes, 64 hex characters, or Base64) | Required |
| `TRIAGEIQ_PUBLIC_BASE_URL` | Base URL used in email links | `http://localhost:8080` |
| `TRIAGEIQ_DEMO_USERS_ENABLED` | Permit seeded demo accounts; local development only | `false` |
| `TRIAGEIQ_BOOTSTRAP_TENANT_NAME`, `..._SLUG`, `..._ADMIN_EMAIL`, `..._ADMIN_NAME`, `..._ADMIN_PASSWORD` | One-time first Admin/workspace bootstrap | Empty |
| `TRIAGEIQ_LLM_PROVIDER` | Chat provider for supported Spring AI deployments: `ollama`, `openai`, or `anthropic` | `ollama` |
| `OLLAMA_CHAT_MODEL` / `OLLAMA_EMBEDDING_MODEL` | Ollama model names | `llama3.2:1b` / `nomic-embed-text` |
| `OLLAMA_BASE_URL` | Ollama server URL for a host-run app | `http://localhost:11434` |
| `OPENAI_API_KEY` / `ANTHROPIC_API_KEY` | Provider credentials for a configured non-Compose deployment | Empty |
| `TRIAGEIQ_RAG_SIMILARITY_THRESHOLD` | Minimum knowledge similarity score | `0.7` |
| `TRIAGEIQ_DRAFT_MIN_CONFIDENCE` | Minimum classifier confidence for a draft | `0.6` |
| `TRIAGEIQ_SMTP_ENABLED` | Enable email delivery | `false` |
| `TRIAGEIQ_AI_AUTO_REPLY_ENABLED` | Allow eligible AI drafts to be sent automatically | `false` |
| `TRIAGEIQ_SMTP_HOST`, `TRIAGEIQ_SMTP_PORT`, `TRIAGEIQ_SMTP_FROM` | SMTP server and sender | Empty / `587` / empty |
| `TRIAGEIQ_SMTP_USERNAME`, `TRIAGEIQ_SMTP_PASSWORD` | SMTP login when authentication is enabled | Empty |
| `TRIAGEIQ_SMTP_AUTH` / `TRIAGEIQ_SMTP_STARTTLS` | SMTP security settings | `true` |
| `TRIAGEIQ_PIPELINE_POLL_INTERVAL` / `TRIAGEIQ_EMAIL_POLL_INTERVAL` | Ticket and email worker poll intervals, in milliseconds | `1000` / `5000` |
| `TRIAGEIQ_PII_TTL_HOURS` | Lifetime of reversible PII masking tokens | `24` |
| `TRIAGEIQ_P0_WEBHOOK_URL` | Optional Slack-compatible P0 alert URL | Empty |

The checked-in Compose file intentionally runs Ollama and disables the hosted
OpenAI/Anthropic auto-configurations. Selecting a hosted provider requires a
deployment configuration that supplies its key and enables that provider.

## First account and demo login

For a new workspace, use **Register a company** on the sign-in page. The first
Admin account is created after its email address is verified. SMTP must be
configured for the verification email. For controlled provisioning, the
`TRIAGEIQ_BOOTSTRAP_*` settings can create the first workspace and Admin at
startup; remove those values after bootstrap.

The seeded `acme` demo workspace includes `client@acme.test`,
`agent@acme.test`, `lead@acme.test`, `admin@acme.test`, and
`auditor@acme.test`. The seed password is `password`. Demo login is disabled
unless `TRIAGEIQ_DEMO_USERS_ENABLED=true`; never enable it in a shared or
production environment.

Login requires a workspace slug:

```powershell
$body = '{"tenantSlug":"acme","email":"client@acme.test","password":"password"}'
$response = Invoke-RestMethod -Uri http://localhost:8080/api/auth/login `
  -Method Post -ContentType application/json -Body $body
$token = $response.accessToken

$adminBody = '{"tenantSlug":"acme","email":"admin@acme.test","password":"password"}'
$adminResponse = Invoke-RestMethod -Uri http://localhost:8080/api/auth/login `
  -Method Post -ContentType application/json -Body $adminBody
$adminToken = $adminResponse.accessToken
```

## API examples

Create a ticket with an authenticated account:

```powershell
$body = '{"subject":"Refund status","body":"My refund has not arrived","customerRef":"customer-01","customerEmail":"customer@example.com"}'
Invoke-RestMethod -Uri http://localhost:8080/api/tickets `
  -Method Post -ContentType application/json `
  -Headers @{ Authorization = "Bearer $token" } -Body $body
```

For a `CLIENT`, the server uses the email address on the authenticated account.
Staff roles may submit tickets for a customer address.

Upload a Markdown knowledge document as an Admin:

```powershell
curl.exe -X POST http://localhost:8080/api/knowledge/docs `
  -H "Authorization: Bearer $adminToken" `
  -F "title=Refund FAQ" `
  -F "file=@faq.md"
```

API documentation is available at <http://localhost:8080/swagger-ui.html>.
Health and Prometheus endpoints:

```text
/actuator/health
/actuator/prometheus
```

## Build and tests

Build the application:

```powershell
mvn -DskipTests package
```

Run the test suite:

```powershell
mvn test
```

The Testcontainers integration test requires a working Docker environment.
WireMock tests cover outbound model requests and PII-leak prevention.

## Security and operations

- API access uses short-lived JWTs. Ticket, user, team, knowledge, and RAG
  operations are scoped to the authenticated workspace.
- Customer accounts can only view tickets they created. Ticket submissions
  from customers use their verified account email.
- Ticket text is masked before AI calls. Sensitive originals are encrypted at
  rest with AES-GCM; reversible PII tokens expire.
- Integration secrets are random, encrypted at rest, and only shown once.
  Webhooks require HMAC signatures, a recent timestamp, and idempotency keys.
- Password-action tokens are single-use, time-limited, and stored as hashes.
- Ticket triage and email delivery use durable database queues with retries.
- Configure HTTPS, rate-limit public signup and recovery endpoints at the
  reverse proxy, monitor failed queue items, and keep backups of the encryption
  key and database.

## Current production boundaries

TriageIQ is a support workflow foundation, not a turnkey connector for every
business system. Before using it for a live support operation, plan for:

- Building and operating adapters for the company's email provider and CRM.
- Connecting order/refund data sources if Agents need verified status lookups.
- Configuring per-company sending identities; the current SMTP sender is shared
  at the application level.
- The automatic-reply switch is currently deployment-wide rather than a
  per-workspace setting.
- Adding provider-specific monitoring, rate limits, delivery/domain
  verification, retention policies, and operational procedures.

The current email intake contract accepts message text and customer metadata;
it does not ingest email attachments. The dashboard's PDF feature is for
workspace knowledge documents, not ticket attachments.
