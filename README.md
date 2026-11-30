# PawCare

**A Shared Care Journey for Every Pet.**

PawCare is a household-based pet care management web platform built with Spring Boot and Thymeleaf. Family members can collaborate to manage pet profiles, health records, vaccinations, recurring care schedules, immutable care logs, automated reminders, and monthly pet expenses with strict household-level data isolation.

## Tech Stack

- **Backend:** Java 17, Spring Boot 3.4, Spring MVC, Spring Data JPA / Hibernate, Spring Security (Session-based), Jakarta Validation, Spring Scheduling
- **Frontend:** Thymeleaf, HTML5, CSS3 (CSS Variables), Vanilla JavaScript, Bootstrap 5.3, Lucide SVG Icons
- **Database:** MySQL 8.x
- **Build & Test:** Maven, JUnit 5, Mockito, Spring Security Test, H2 (test scope)
- **Architecture:** Modular Monolith + Layered Architecture

## Requirements

- Java 17 (JDK 17+)
- Apache Maven 3.9+
- MySQL 8.x running locally (or remote MySQL instance)
- Git

## Project Documentation

- [01 – Business Analysis & Project Specification](docs/01-business-analysis-and-specification.md)
- [02 – Database Design & Backend Architecture](docs/02-database-and-backend-architecture.md)
- [03 – UI/UX & Thymeleaf Frontend Design](docs/03-ui-ux-and-thymeleaf-design.md)
- [04 – Web Controller, Security & Integration Design](docs/04-controller-security-and-integration-design.md)

## Installation & Local Setup

1. **Clone the repository:**
   ```bash
   git clone <your-repository-url>
   cd PawCare
   ```

2. **Create local MySQL database:**
   ```sql
   CREATE DATABASE pawcare_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

3. **Configure environment variables (never commit real secrets):**
   Copy `.env.example` to `.env` (already excluded by `.gitignore`) or export environment variables in your shell/IDE:
   - `DB_URL` — JDBC connection URL for your MySQL database
   - `DB_USERNAME` — MySQL username
   - `DB_PASSWORD` — MySQL password
   - `SPRING_PROFILES_ACTIVE=local`

   Example in PowerShell (current session only):
   ```powershell
   $env:DB_URL="jdbc:mysql://localhost:3306/pawcare_db?useSSL=false&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true"
   $env:DB_USERNAME="your_db_username"
   $env:DB_PASSWORD="your_db_password"
   ```

## Running the Project

- **Build & run tests (uses isolated H2 test profile):**
  ```bash
  mvn test
  ```

- **Start the application locally (requires `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`):**
  ```bash
  mvn spring-boot:run
  ```
  Then open `http://localhost:8080/` in your browser.

## Deployment Notes (Render)

Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_PROFILES_ACTIVE=prod`, `JPA_DDL_AUTO=validate`, and `SESSION_COOKIE_SECURE=true` in **Render Dashboard → Environment Variables**.
