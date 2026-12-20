# ServDesk Tech+ (Spring Boot + MySQL Edition)

Enterprise IT Service Hub featuring **Outage Storm Shield**, **Live Ticking SLA Timers**, **Kanban Drag-and-Drop**, **Diagnostic File Attachments (MySQL LONGBLOB)**, **Employee CSAT Star Ratings**, **BCrypt + Spring Security RBAC**, and a **Permanent MySQL Audit Vault**.

Your existing frontend (`index.html`, `styles.css`, and updated `app.js`) is served directly from `src/main/resources/static/` and wired to Spring Boot REST APIs.

---

## Prerequisites

1. **Java 17 or higher** (JDK 17 / JDK 21)
2. **Maven 3.8+** (or open `pom.xml` in IntelliJ IDEA / Eclipse / VS Code)
3. **MySQL 8.0+** running locally on port `3306`

---

## Database Setup (MySQL)

By default, `application.properties` connects to:
- **URL**: `jdbc:mysql://localhost:3306/servdesk_tech?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`
- **Username**: `root` (override with `DB_USER` env var)
- **Password**: `root` (override with `DB_PASS` env var)

Hibernate (`spring.jpa.hibernate.ddl-auto=update`) automatically creates the `servdesk_tech` schema and tables on first launch. An equivalent reference SQL script is also available at `database/schema.sql`.

---

## Running the Application

Set your MySQL credentials if different from `root`/`root`, then run:

```powershell
$env:DB_USER="root"
$env:DB_PASS="your_mysql_password"
mvn spring-boot:run
```

Then open **http://localhost:8080** in your browser.

---

## Pre-Seeded Demo Accounts (`@myserv.com`)

Seeded automatically by `DataInitializer` with BCrypt-hashed passwords when `employees` is empty:
- **Admin**: `admin@myserv.com` / `admin123`
- **IT Support Tier**: `alex.rivera@myserv.com` / `alex.`
- **Corporate Employee**: `sarah.jenkins@myserv.com` / `sarah`

---

## REST API Endpoints

- `POST /api/auth/login` — Corporate `@myserv.com` login (Spring Security HTTP session)
- `POST /api/auth/vendor-login` — Isolated Third-Party Vendor MFA/TOTP login
- `GET /api/auth/me` — Check active session
- `PUT /api/auth/profile` — Update password (all roles) & display name (`ADMIN` only)
- `POST /api/auth/logout` — Invalidate session
- `GET /api/employees` | `POST /api/employees` | `DELETE /api/employees` — Staff directory (`ADMIN` / `SERVICE_PROVIDER`)
- `GET /api/tickets` | `GET /api/tickets/{key}` | `POST /api/tickets` (Multipart)
- `GET /api/tickets/match?q=...` — Outage Storm Shield real-time matcher
- `POST /api/tickets/{key}/subscribe` — One-click "+1 Affected" subscription & auto-escalation at 5+ users
- `PATCH /api/tickets/{key}/status` | `/priority` | `/assignee`
- `POST /api/tickets/{key}/replies` | `/csat`
- `GET /api/tickets/{key}/attachments/{id}` — Download/preview attachment from MySQL
- `DELETE /api/tickets/active-queue` — Clear active queue while preserving MySQL Audit Vault
- `GET /api/vault` | `GET /api/vault/export` — Role-scoped Permanent Audit Vault & JSON export
