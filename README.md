# TrackPoint

A multi-track hiring platform for **Jobs**, **Internships**, and **Freelance** work — connecting students, freelancers, and companies.

## Tech Stack

| Layer    | Technology                                      |
|----------|-------------------------------------------------|
| Backend  | Java 17, Spring Boot 3.3.4, Spring Security, JWT |
| Database | MongoDB                                         |
| Frontend | React 18, Vite, React Router v6, Axios          |

---

## Project Structure

```
job-platform/
├── backend/          # Spring Boot application
│   ├── pom.xml
│   └── src/main/java/com/jobplatform/
│       ├── config/       # Security, CORS, MongoDB, Web MVC
│       ├── controller/   # REST endpoints
│       ├── dto/          # Request / Response objects
│       ├── exception/    # Custom exceptions + global handler
│       ├── mapper/       # Entity ↔ DTO converters
│       ├── model/        # MongoDB documents
│       ├── repository/   # Spring Data Mongo repositories
│       ├── security/     # JWT, UserPrincipal, filters
│       └── service/      # Business logic (interfaces + impls)
└── frontend/         # React / Vite application
    ├── index.html
    └── src/
        ├── api/          # Axios client + API calls
        ├── components/   # Navbar, TagInput, TrackPills, etc.
        ├── context/      # AuthContext
        ├── pages/        # Route-level page components
        └── routes/       # ProtectedRoute
```

---

## SOLID Principles Applied

| Principle | Where |
|-----------|-------|
| **S** — Single Responsibility | Mapper classes handle only entity↔DTO conversion; services handle only business logic; controllers only handle HTTP |
| **O** — Open/Closed | `FileStorageService` interface — swap `LocalFileStorageServiceImpl` for an S3 implementation without touching callers |
| **L** — Liskov Substitution | `SeekerProfileServiceImpl` and `CompanyProfileServiceImpl` both implement `ProfileService<R,S>` and `RoleProfileService` interchangeably |
| **I** — Interface Segregation | `RoleProfileService` is a focused marker interface (2 methods) separate from the generic `ProfileService<R,S>` |
| **D** — Dependency Inversion | `ProfileServiceRegistry` depends on `List<RoleProfileService>` (abstraction), not on concrete service classes; Spring injects all implementations automatically |

The `ProfileServiceRegistry` uses the **Strategy pattern** — it builds a `Map<Role, RoleProfileService>` at startup and dispatches `GET /api/profile/me` to the right service without any `if/else` chains.

---

## Getting Started

### Prerequisites
- Java 17+
- Maven 3.8+
- MongoDB running locally on port 27017
- Node.js 18+

### 1. Start MongoDB

```bash
mongod --dbpath C:\data\db
```

### 2. Run the Backend

```bash
.\mvnw.cmd spring-boot:run
```

The API will be available at `http://localhost:8082/api`. By default, the backend connects to the `job_platform` database on the local MongoDB server at `mongodb://localhost:27017/job_platform`. Set `MONGODB_URI` to use another MongoDB connection string.

To override the JWT secret (recommended for production):
```bash
$env:JWT_SECRET="your-very-long-secret-key"
.\mvnw.cmd spring-boot:run
```

### 3. Run the Frontend

```bash
cd frontend
npm install
npm run dev
```

The Vite development server proxies `/api` requests to the backend at `http://localhost:8082`. Open [http://localhost:5173](http://localhost:5173). Set `VITE_API_BASE_URL` when the frontend needs to use a different API URL.

---

## API Reference

### Auth

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/auth/register` | Public | Register a new user |
| POST | `/api/auth/login` | Public | Login and receive JWT |

**Register body:**
```json
{
  "name": "Ada Lovelace",
  "email": "ada@example.com",
  "password": "secret123",
  "role": "STUDENT"
}
```
Roles: `STUDENT`, `FREELANCER`, `COMPANY`

**Login body:**
```json
{
  "email": "ada@example.com",
  "password": "secret123"
}
```

Both return:
```json
{
  "token": "<jwt>",
  "userId": "...",
  "name": "Ada Lovelace",
  "email": "ada@example.com",
  "role": "STUDENT"
}
```

### Profile

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| GET | `/api/profile/me` | Bearer | Get current user's profile |
| PUT | `/api/profile/seeker` | Bearer (STUDENT/FREELANCER) | Update seeker profile |
| PUT | `/api/profile/company` | Bearer (COMPANY) | Update company profile |
| POST | `/api/profile/seeker/cv` | Bearer (STUDENT/FREELANCER) | Upload CV (multipart) |

---

## User Roles

| Role | Profile Fields |
|------|---------------|
| `STUDENT` | Skills, Experience, Projects, GitHub Link, CV, Preferred Sectors |
| `FREELANCER` | Same as Student |
| `COMPANY` | Company Name, Description, Website, Location |

Students and Freelancers share a single `seeker_profiles` MongoDB collection since their profile structure is identical. This avoids code duplication while keeping the role distinction meaningful.

---

## Sectors

The platform supports three tracks, referenced in seeker `preferredSectors` and (in Phase 2) on listings:
- `JOB`
- `INTERNSHIP`
- `FREELANCING`

### Applications

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/applications` | Bearer (STUDENT/FREELANCER) | Apply to a listing |
| GET | `/api/applications/my` | Bearer (STUDENT/FREELANCER) | My applications |
| GET | `/api/applications/check/{listingId}` | Bearer (STUDENT/FREELANCER) | Check if already applied |
| GET | `/api/applications/listing/{listingId}` | Bearer (COMPANY) | View applications for a listing |
| PUT | `/api/applications/{id}/status` | Bearer (COMPANY) | Shortlist or reject an applicant |

**Apply body:**
```json
{
  "listingId": "...",
  "coverNote": "I'm a great fit because…"
}
```

**Status update body:**
```json
{ "status": "SHORTLISTED" }
```
Status values: `PENDING`, `SHORTLISTED`, `REJECTED`

### Interviews

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/interviews` | Bearer (COMPANY) | Schedule an interview |
| GET | `/api/interviews/my` | Bearer (STUDENT/FREELANCER) | Seeker's upcoming interviews |
| GET | `/api/interviews/company` | Bearer (COMPANY) | All company interviews |
| GET | `/api/interviews/listing/{listingId}` | Bearer (COMPANY) | Interviews for a listing |
| PUT | `/api/interviews/{id}/reschedule` | Bearer (COMPANY) | Reschedule |
| PUT | `/api/interviews/{id}/cancel` | Bearer (any) | Cancel (company or seeker) |
| PUT | `/api/interviews/{id}/complete` | Bearer (COMPANY) | Mark as completed |

**Schedule body:**
```json
{
  "applicationId": "...",
  "scheduledAt": "2026-09-01T10:00:00Z",
  "durationMinutes": 45,
  "meetingLink": "https://meet.google.com/abc",
  "notes": "Bring portfolio examples"
}
```

### Ratings

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/ratings` | Bearer (COMPANY) | Rate a seeker after a completed interview |
| GET | `/api/ratings/my` | Bearer (STUDENT/FREELANCER) | View own rating summary |
| GET | `/api/ratings/seeker/{seekerId}` | Bearer (any) | View a seeker's public ratings |

**Rate body:**
```json
{
  "interviewId": "...",
  "score": 4,
  "comment": "Strong communicator, solid React fundamentals."
}
```
Score: 1–5. One rating per company per interview (duplicates return 409).

---

## Phase 2 Roadmap

- [x] Job / Internship / Freelance listing creation (Company)
- [x] Auto-matching (filter candidates by skills & sector)
- [x] Application flow (seekers apply, companies shortlist / reject)
- [x] In-platform interview scheduling (schedule, reschedule, complete, cancel)
- [x] Candidate ratings and reviews (1–5 stars + written feedback, histogram summary)
- [ ] Skills assessments / exams
- [ ] Real-time notifications (WebSocket or polling)
- [ ] S3 file storage (swap `LocalFileStorageServiceImpl`)
- [ ] Email verification on registration

---

## Design Notes (Frontend)

Brand name: **TrackPoint**

Design tokens live in `src/index.css` as CSS custom properties. Key decisions:
- Surface: `#F4F6F4` (light sage-grey) — avoids sterile white
- Primary: `#0F6B5C` (deep teal) — signals trust without corporate cliché
- Accent: `#E8A33D` (amber) — internship/opportunity warmth
- Fonts: Space Grotesk (display), Inter (body), JetBrains Mono (badges/labels)
- Signature element: **TrackPills** — the three-track pill row on auth screens
