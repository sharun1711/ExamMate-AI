12/15/2026//# ExamMate AI

An AI-powered examination preparation platform that helps students extract questions from PDF question papers, generate structured exam-ready answers (tailored by marks, page length, language, diagrams, tables, and examples), and manage their personal study history.

---

## Features

- **Secure Student Accounts (Email + Google OAuth 2.0)**: Registration, login, BCrypt password hashing, Google OAuth 2.0 Sign-In with verified-email account linking, stateless JWT authentication, and server-side token revocation on logout.
- **Strict Data Isolation**: Every question paper, question, and generated answer is scoped to its owner (`401 Unauthorized` for missing/invalid tokens, `403 Forbidden` for cross-user access).
- **PDF Question Paper Upload & Parsing**: Drag-and-drop PDF upload (up to 10 MB) with Apache PDFBox text extraction, supporting structured `PART A / B / C` papers as well as general numbered question papers.
- **Multi-Provider AI Model Hub**:
  - Supports **Google Gemini** (`gemini-3.8-flash`, `gemini-4-hydrogen`, `gemini-4-neon`, `gemini-4-carbon`), **Anthropic Claude** (`claude-sonnet-5-5`, `claude-opus-5-5`, `claude-haiku-5-5`), **Moonshot AI (Kimi)** (`kimi-k3.1-pro`, `kimi-k3.1-pro-highspeed`), **Groq** (`openai/gpt-oss-120b`, `openai/gpt-oss-20b`, `qwen/qwen3.8-27b`), and **Tencent Hunyuan** (`hunyuan-turbos-latest`, `hunyuan-lite`) via an extensible `AIProvider` + `AIModelRegistry` architecture.
  - Displays provider availability, capabilities, and live provider health checks (`/api/ai/health`).
  - Supports both uploaded paper questions and manual free-text questions, plus optional automatic fallback on quota/rate-limit errors.
- **Answer History & Editing**: Searchable and filterable history, formatted Markdown viewer (`react-markdown` + `remark-gfm`), clipboard copy, inline editing (`PUT /api/answers/{id}`), and deletion.
- **Customizable Study Workspace & 3D Runner**: Dashboard statistics, 8 Glassmorphism themes + 4 solid themes, 11 Google Fonts, custom color/blur personalization studio, and the Three.js **Academy Scholar Run** 3D endless runner.

---

## Technology Stack

| Layer | Technology |
| --- | --- |
| Frontend | React 19, Vite 8, Three.js, `react-markdown`, `remark-gfm` |
| Backend | Java 21, Spring Boot 4.0.8, Spring Security, Spring OAuth2 Client, Spring Data JPA, Maven |
| Database | PostgreSQL (database name: `exammate`) |
| PDF Processing | Apache PDFBox 3.0.6 |
| Auth | JJWT 0.12.6 (HMAC-SHA JWT), BCrypt |
| AI Providers | Google GenAI SDK (`google-genai` 1.29.0), Groq OpenAI-compatible Chat API |
| Deployment | Docker (`backend/Dockerfile`), Render (`render.yaml`), Vercel (`frontend/vercel.json`) |

---

## Architecture

```text
ExamMate-AI/
├── .env.example                 # Environment variable template (placeholders only)
├── render.yaml                  # Render Blueprint (PostgreSQL + Docker backend + static frontend)
├── README.md
├── backend/
│   ├── Dockerfile               # Multi-stage Maven + Java 21 JRE container build
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/exammate/backend/
│       │   ├── config/          # SecurityConfig, PasswordConfig, DatabaseUrlEnvironmentPostProcessor, SchemaCompatibilityRunner
│       │   ├── controller/      # AuthController, QuestionPaperController, AnswerController, AnswerHistoryController, HealthController
│       │   ├── dto/             # Validated request & response DTOs
│       │   ├── entity/          # User, QuestionPaper, Question, Answer
│       │   ├── exception/       # ApiException, GlobalExceptionHandler
│       │   ├── repository/      # Spring Data JPA repositories
│       │   ├── security/        # JwtAuthenticationFilter
│       │   └── service/         # AIProvider, AIProviderFactory, GeminiService, GroqService, AnswerGenerationService, AnswerFormatService, PdfService, QuestionParserService, JwtService, TokenBlacklistService, CurrentUserService
│       ├── main/resources/
│       │   ├── application.properties
│       │   ├── application-prod.properties
│       │   └── application-local.properties (gitignored, optional local overrides)
│       └── test/                # JUnit 5 unit & SpringBootTest MockMvc integration tests (H2 PostgreSQL mode)
└── frontend/
    ├── index.html
    ├── package.json
    ├── vercel.json              # SPA routing config for Vercel
    └── src/
        ├── services/api.js      # Central API client with JWT, progress upload, and 401 handling
        ├── App.jsx
        ├── Dashboard.jsx
        ├── Sidebar.jsx
        └── ExamMateAdventure.jsx
```

---

## Prerequisites

- **Java 21+** (tested with OpenJDK 21 / 25)
- **Maven** (or included `./mvnw` / `.\mvnw.cmd` wrapper)
- **Node.js 20+** and **npm**
- **PostgreSQL 14+**

---

## Local Setup & Running

### 1. PostgreSQL Setup

Create the database:

```sql
CREATE DATABASE exammate;
```

Tables (`users`, `question_papers`, `questions`, `answers`) and indexes are managed safely by Hibernate (`ddl-auto=update`) plus `SchemaCompatibilityRunner`, without deleting existing rows.

### 2. Environment Variables

Copy `.env.example` for reference and configure your environment variables (never commit real secrets):

| Variable | Description | Example / Default |
| --- | --- | --- |
| `EXAMMATE_JWT_SECRET` | HMAC secret (>= 32 bytes). Required in `prod`. | Random 32+ char string |
| `GOOGLE_CLIENT_ID` | Google OAuth 2.0 Client ID (optional locally) | `...apps.googleusercontent.com` |
| `GOOGLE_CLIENT_SECRET` | Google OAuth 2.0 Client Secret (optional locally) | — |
| `OAUTH2_FRONTEND_REDIRECT_URI` | Frontend URL receiving `?oauth_code=...` after Google login | `http://localhost:5173` |
| `DATABASE_URL` | PostgreSQL JDBC URL or `postgres://` / `postgresql://` URL | `jdbc:postgresql://localhost:5432/exammate` |
| `DATABASE_USERNAME` | PostgreSQL username (optional if embedded in URL) | `postgres` |
| `DATABASE_PASSWORD` | PostgreSQL password (optional if embedded in URL) | — |
| `GEMINI_API_KEY` | Google Gemini API key | — |
| `GEMINI_MODEL` | Default Gemini model ID | `gemini-3.8-flash` |
| `ANTHROPIC_API_KEY` | Anthropic Claude API key | — |
| `ANTHROPIC_MODEL` | Default Claude model ID | `claude-sonnet-5-5` |
| `MOONSHOT_API_KEY` | Moonshot AI (Kimi) API key | — |
| `KIMI_MODEL` | Default Kimi model ID | `kimi-k3.1-pro` |
| `GROQ_API_KEY` | Groq API key | — |
| `GROQ_MODEL` | Default Groq model ID | `openai/gpt-oss-120b` |
| `HUNYUAN_API_KEY` | Tencent Hunyuan API key | — |
| `HUNYUAN_MODEL` | Default Hunyuan model ID | `hunyuan-turbos-latest` |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed frontend origins | `http://localhost:5173,http://localhost:4173` |
| `RATE_LIMIT_ENABLED` | Enable/disable API rate limiting | `true` |
| `RATE_LIMIT_TRUSTED_PROXIES` | Comma-separated trusted proxy IPs/CIDRs for `X-Forwarded-For` | `""` (ignores header) |
| `RATE_LIMIT_LOGIN_MAX` / `RATE_LIMIT_LOGIN_WINDOW_SECONDS` | `POST /api/auth/login` limit per IP | `10` / `60` |
| `RATE_LIMIT_REGISTER_MAX` / `RATE_LIMIT_REGISTER_WINDOW_SECONDS` | `POST /api/auth/register` limit per IP | `8` / `60` |
| `RATE_LIMIT_GENERATE_MAX` / `RATE_LIMIT_GENERATE_WINDOW_SECONDS` | `POST /api/answers/generate` limit per user (or IP if unauth) | `20` / `60` |
| `RATE_LIMIT_UPLOAD_MAX` / `RATE_LIMIT_UPLOAD_WINDOW_SECONDS` | `POST /api/question-paper/upload` limit per user (or IP if unauth) | `10` / `60` |
| `RATE_LIMIT_AI_HEALTH_MAX` / `RATE_LIMIT_AI_HEALTH_WINDOW_SECONDS` | `GET /api/ai/health` limit per user (or IP if unauth) | `12` / `60` |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`prod` for production) | `default` |
| `VITE_API_BASE_URL` | Frontend build/runtime backend base URL | `http://localhost:8080` |

### 2b. Google Cloud Console OAuth 2.0 Setup

1. Open **Google Cloud Console -> APIs & Services -> Credentials**.
2. Configure the **OAuth consent screen** (`External` or `Internal`) with scopes `openid`, `profile`, `email`.
3. Create an **OAuth 2.0 Client ID** (Application type: **Web application**).
4. Add **Authorized redirect URIs** pointing to the backend callback:
   - Local: `http://localhost:8080/login/oauth2/code/google`
   - Production: `https://<your-backend-domain>/login/oauth2/code/google`
5. Set `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, and `OAUTH2_FRONTEND_REDIRECT_URI` (e.g., `http://localhost:5173` locally or `https://<your-frontend-domain>` in production) on the backend.

Alternatively, for local backend development you can keep a gitignored `backend/src/main/resources/application-local.properties` file.

### 3. Start the Backend

From `backend/`:

```powershell
# Windows PowerShell (set keys if not already in system environment)
$env:GEMINI_API_KEY="your-gemini-key"
$env:GROQ_API_KEY="your-groq-key"
.\mvnw.cmd spring-boot:run
```

Backend runs at `http://localhost:8080`. Health check: `GET http://localhost:8080/api/health`.

### 4. Start the Frontend

From `frontend/`:

```powershell
npm install
npm run dev
```

Frontend runs at `http://localhost:5173`.

---

## Testing

### Backend Tests

From `backend/` (uses embedded H2 in PostgreSQL compatibility mode so local `exammate` data is untouched):

```powershell
.\mvnw.cmd test
```

### Frontend Lint & Production Build

From `frontend/`:

```powershell
npm run lint
npm run build
```

---

## API Documentation

All endpoints except `/api/auth/register`, `/api/auth/login`, and `/api/health` require `Authorization: Bearer <jwt_token>`.

### Health
- `GET /api/health` — Returns service and PostgreSQL database connectivity (`200 UP` or `503 DOWN`).

### Authentication
- `GET /api/auth/providers` — Returns `{ "emailPassword": true, "google": boolean }`.
- `POST /api/auth/register` — Register a student (`name`, `email`, `password` min 6 chars) -> `201 Created`.
- `POST /api/auth/login` — Authenticate (`email`, `password`) -> `200 OK` with `{ userId, name, email, token }`.
- `GET /oauth2/authorization/google` — Initiates Google OAuth 2.0 login and redirects back with `?oauth_code=...`.
- `POST /api/auth/oauth2/exchange` — Exchanges a one-time OAuth code for `{ userId, name, email, token }`.
- `GET /api/auth/me` — Get current user profile -> `200 OK`.
- `POST /api/auth/logout` — Revoke current JWT token -> `200 OK`.

### Question Papers
- `POST /api/question-paper/upload` — Multipart form (`file`: `.pdf` <= 10 MB) -> extracts questions and returns `{ questionPaperId, fileName, questions }`.
- `GET /api/question-paper` — List current user's uploaded papers (`id`, `fileName`, `questionCount`, `createdAt`).
- `GET /api/question-paper/{id}/questions` — List extracted questions for an owned paper (`403` if owned by another user, `404` if missing).
- `DELETE /api/question-paper/{id}` — Delete an owned paper while preserving previously saved answers (`403` if owned by another user).

### Answer Generation, Model Hub & History

> **Rate Limiting Note (Single-Instance Only):** Rate limits on `POST /api/auth/login`, `POST /api/auth/register`, `POST /api/answers/generate`, `POST /api/question-paper/upload`, and `GET /api/ai/health` are tracked in-memory per JVM (`ConcurrentHashMap` sliding window) and return HTTP `429` with `Retry-After`. This protects a single-instance backend cleanly; horizontally scaled multi-instance deployments require a shared distributed store such as Redis.
- `GET /api/ai/models` — Lists all registered AI providers, models, tiers, capabilities, and credential availability.
- `GET /api/ai/health` — Runs live health/credential checks across all configured providers (or `?provider=<id>`).
- `GET /api/answers/providers` — Returns `{ "<provider>": boolean }` indicating server-configured providers.
- `POST /api/answers/generate` — Generate and save an answer (`question`, optional `questionId`, `marks`, `expectedLength`, `language`, `aiProvider`, `model`, `includeDiagram`, `includeTable`, `includeExamples`, `allowFallback`).
- `GET /api/answers/history` — List current user's saved answers (newest first).
- `GET /api/answers/{id}` — Retrieve an owned saved answer (`403` if owned by another user, `404` if missing).
- `PUT /api/answers/{id}` — Update an owned saved answer's text, question, or marks (`403` if owned by another user).
- `DELETE /api/answers/{id}` — Delete an owned saved answer (`403` if owned by another user).

---

## Production Deployment

### Backend on Render (Docker / Java 21)

Render requires **Docker** (not Node.js) for Java/Spring Boot:

1. Create a PostgreSQL instance on Render (`exammate`).
2. Create a Web Service using **Docker** pointing to `backend/Dockerfile` (root directory `backend`), or deploy via the root `render.yaml` Blueprint.
3. Configure environment variables on the Render Web Service:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `EXAMMATE_JWT_SECRET=<random-32+-char-secret>`
   - `DATABASE_URL=<Render PostgreSQL connection string or jdbc:postgresql://...>`
   - `GEMINI_API_KEY=<your-key>`
   - `GROQ_API_KEY=<your-key>`
   - `CORS_ALLOWED_ORIGINS=https://your-frontend-domain.vercel.app`
4. Set Health Check Path to `/api/health`.

### Frontend on Vercel or Render Static Site

1. Set Root Directory to `frontend`.
2. Build Command: `npm ci && npm run build`
3. Output Directory: `dist`
4. Environment Variable: `VITE_API_BASE_URL=https://your-backend-service.onrender.com`
5. Ensure `CORS_ALLOWED_ORIGINS` on the backend includes your deployed frontend URL.
