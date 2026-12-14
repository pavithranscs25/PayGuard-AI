# 🔐 SentinelPay
### Post-Transaction Integrity Verification System for Financial Transactions

<p align="center">
</p>

<p align="center">
  <strong>Verify the Transaction. Protect the Integrity. Build Trust.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring%20Boot-Backend-6DB33F?logo=springboot" alt="Spring Boot">
  <img src="https://img.shields.io/badge/React-Frontend-61DAFB?logo=react" alt="React">
  <img src="https://img.shields.io/badge/MySQL-Database-4479A1?logo=mysql" alt="MySQL">
  <img src="https://img.shields.io/badge/Security-SHA--256-red" alt="SHA-256">
  <img src="https://img.shields.io/badge/Authentication-JWT-blue" alt="JWT">
  <img src="https://img.shields.io/badge/Status-Working%20Prototype-success" alt="Project Status">
</p>

---

## 📌 Overview

**SentinelPay** is a security-focused fintech application designed to verify the integrity of financial transaction records after they have been stored in a database.

Traditional financial applications focus on processing, storing, and retrieving transactions. However, determining whether a transaction record has been modified after storage is another important security challenge.

SentinelPay addresses this challenge by introducing a lightweight cryptographic integrity-verification layer using the **SHA-256 hashing algorithm**.

For every transaction, the system generates a unique cryptographic fingerprint, stores the corresponding integrity record, and later regenerates the hash to identify possible unauthorized modifications.

Instead of replacing existing financial databases with blockchain, SentinelPay strengthens conventional database-driven applications with an additional integrity-verification mechanism.

## 🖥️ Application Preview

<!-- Replace these paths with actual application screenshots -->

<p align="center">
  <br>
  <em>SentinelPay Dashboard</em>
</p>

<p align="center">
  <br>
  <em>Secure Transaction Interface</em>
</p>

<p align="center">
  <br>
  <em>Transaction Integrity Verification</em>
</p>

---

## 🚨 Problem Statement

Financial institutions and fintech applications rely heavily on databases to store sensitive transaction records.

However, storing transaction data in a database does not automatically provide a mechanism to determine whether the information has been modified after storage.

For example:

- A transaction amount could be modified.
- A transaction status could be changed.
- Sender or receiver information could be manipulated.
- Historical transaction records could be altered.

This creates an important security question:

> How can an existing transaction database verify that a transaction record has not been modified after it was stored?

SentinelPay addresses this problem through cryptographic fingerprinting and post-transaction integrity verification.

## 💡 Our Solution

SentinelPay generates a SHA-256 cryptographic fingerprint for every transaction.

The generated hash acts as an integrity reference for the transaction's original data.

During subsequent verification, the system retrieves the current transaction information, generates a new SHA-256 hash, and compares it with the previously stored hash.

If both hashes match, the transaction data remains consistent with the recorded fingerprint.

If they differ, the system identifies a possible modification.

### 🔄 Transaction Integrity Workflow

```mermaid
flowchart TD
    A[Transaction Created] --> B[Store in MySQL]
    B --> C[Extract Transaction Attributes]
    C --> D[Generate SHA-256 Hash]
    D --> E[Store Integrity Record]
    E --> F[Later Verification]
    F --> G[Retrieve Transaction]
    G --> H[Regenerate SHA-256 Hash]
    H --> I{Compare Hashes}
    I -->|Match| J[Integrity Valid]
    I -->|Mismatch| K[Possible Tampering Detected]

    style J fill:#d4edda,stroke:#28a745,color:#155724
    style K fill:#f8d7da,stroke:#dc3545,color:#721c24
```

## 🏗️ System Architecture

SentinelPay follows a layered architecture with a React frontend, Spring Boot backend, authentication layer, integrity verification service, and MySQL persistence layer.

### Architecture Diagram

```mermaid
flowchart TB
    U[User]
    FE[React + Vite Frontend]
    API[Spring Boot REST API]

    U --> FE
    FE -->|Axios / HTTP Requests| API

    API --> SEC[Spring Security]
    API --> JWT[JWT Authentication]
    API --> PAY[Payment Service]
    API --> INT[Integrity Service]

    PAY --> DB[(MySQL Database)]
    INT --> HASH[SHA-256 Hashing]
    HASH --> IR[Integrity Records]
    IR --> DB

    DB --> USERS[Users]
    DB --> TRANS[Transactions]
    DB --> INTEGRITY[Integrity Records]
```

### Architecture Components

| Component | Responsibility |
|---|---|
| React + Vite | User interface |
| Axios | Frontend-backend communication |
| Spring Boot | REST API and business logic |
| Spring Security | Application security |
| JWT | User authentication |
| Payment Service | Transaction processing |
| Integrity Service | Transaction verification |
| SHA-256 | Cryptographic fingerprint generation |
| MySQL | Persistent data storage |

---

## 🔐 How SHA-256 Integrity Verification Works

SentinelPay uses SHA-256 to generate a fixed-length cryptographic hash from important transaction attributes.

### Transaction Attributes

The following attributes are used to construct the transaction fingerprint:

- Transaction ID
- Sender
- Receiver
- Amount
- Transaction Status
- Timestamp

### Example

Original transaction:

```text
Transaction ID : 101
Sender         : Alice
Receiver       : Bob
Amount         : 5000
Status         : SUCCESS
Timestamp      : 2026-08-22T10:30:00
```

The transaction attributes are combined into a deterministic string:

```text
101|Alice|Bob|5000|SUCCESS|2026-08-22T10:30:00
```

This string is processed using SHA-256.

```text
Transaction Data
       |
       v
SHA-256 Algorithm
       |
       v
Cryptographic Fingerprint
       |
       v
Integrity Record
```

### Verification Scenario

Suppose the original transaction amount is ₹5,000.

Later, someone modifies the amount to ₹50,000.

The system regenerates the SHA-256 hash using the modified transaction information.

Since the transaction data has changed, the resulting hash will differ.

| Original Hash | Current Hash | Result |
|---|---|---|
| Matching | Matching | VALID |
| Different | Different | TAMPERED |

```mermaid
flowchart TD
    A[Retrieve Transaction] --> B[Generate Current SHA-256]
    B --> C[Compare With Stored Hash]
    C --> D{Hashes Match?}
    D -->|Yes| E[VALID]
    D -->|No| F[TAMPERED]

    style E fill:#d4edda,stroke:#28a745,color:#155724
    style F fill:#f8d7da,stroke:#dc3545,color:#721c24
```

**Important:** SHA-256 provides integrity checking, not encryption. It does not conceal transaction information.

---

## ✨ Key Features

| Feature | Description |
|---|---|
| 🔐 SHA-256 Fingerprinting | Generates cryptographic fingerprints for transactions. |
| 🛡️ Integrity Verification | Verifies transaction data after storage. |
| 🚨 Tamper Detection | Identifies mismatches between stored and regenerated hashes. |
| 👤 JWT Authentication | Provides token-based authentication. |
| 🔒 Spring Security | Protects application endpoints. |
| 💳 Transaction Processing | Supports secure financial transaction workflows. |
| 📊 Transaction History | Retrieves historical transaction records. |
| 🔍 Integrity Checking | Verifies individual transaction records. |
| 🗄️ MySQL Persistence | Stores users, transactions, and integrity records. |
| 🌐 REST APIs | Provides backend communication through REST endpoints. |
| 🧪 Postman Testing | Supports API testing and validation. |
| ⚡ React Frontend | Provides an interactive user interface. |

---

## 🔄 Application Workflow

### 1. User Registration

```mermaid
flowchart TD
    A[User Registration] --> B[Registration API]
    B --> C[Input Validation]
    C --> D[Password Hashing]
    D --> E[Save User in MySQL]
```

### 2. User Authentication

```mermaid
flowchart TD
    A[User Credentials] --> B[Login API]
    B --> C[Spring Security Authentication]
    C --> D[Generate JWT]
    D --> E[Return JWT to Client]
    E --> F[Access Protected APIs]
```

### 3. Payment Processing

```mermaid
flowchart TD
    A[Authenticated User] --> B[JWT Validation]
    B --> C[Payment API]
    C --> D[Transaction Validation]
    D --> E[Store Transaction]
    E --> F[Generate SHA-256]
    F --> G[Store Integrity Record]
```

### 4. Transaction Verification

```mermaid
flowchart TD
    A[Transaction ID] --> B[Fetch Transaction]
    B --> C[Regenerate Hash]
    C --> D[Compare Stored Hash]
    D --> E{Result}
    E -->|Match| F[Integrity Valid]
    E -->|Mismatch| G[Possible Tampering]
```

---

## 🛠️ Technology Stack

### Frontend

- React.js
- Vite
- JavaScript
- Axios
- React Router
- CSS

### Backend

- Java 21
- Spring Boot
- Spring Web
- Spring Data JPA
- Hibernate
- Spring Security
- JWT
- Lombok
- Jakarta Validation

### Database

- MySQL
- MySQL Workbench

### Security

- SHA-256 Cryptographic Hashing
- JWT Authentication
- Spring Security
- Transaction Integrity Verification

### Development & Testing

- IntelliJ IDEA
- Visual Studio Code
- Maven
- Git
- GitHub
- Postman

---

## 📡 API Documentation

SentinelPay exposes RESTful endpoints for authentication, payment processing, transaction history, and integrity verification.

### Authentication APIs

| Method | Endpoint | Description |
|---|---|---|
| POST | `/auth/register` | Register a new user |
| POST | `/auth/login` | Authenticate and generate JWT |

### Payment APIs

| Method | Endpoint | Description |
|---|---|---|
| POST | `/payment/send` | Create a transaction |
| GET | `/payment/history` | Retrieve transaction history |

### Integrity Verification API

| Method | Endpoint | Description |
|---|---|---|
| GET | `/integrity/verify/{transactionId}` | Verify transaction integrity |

### Example API Request

```http
GET /integrity/verify/101
```

### Successful Verification Response

```json
{
  "transactionId": 101,
  "integrityStatus": "VALID",
  "message": "Transaction integrity verified successfully"
}
```

### Possible Tampering Response

```json
{
  "transactionId": 101,
  "integrityStatus": "TAMPERED",
  "message": "Possible transaction tampering detected"
}
```

---

## 📂 Project Structure

```text
SentinelPay/
│
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── services/
│   │   └── ...
│   ├── package.json
│   └── vite.config.js
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/
│   │   │   │       └── securepay/
│   │   │   │           └── backend/
│   │   │   │               ├── controller/
│   │   │   │               ├── service/
│   │   │   │               ├── repository/
│   │   │   │               ├── entity/
│   │   │   │               ├── security/
│   │   │   │               └── config/
│   │   │   └── resources/
│   │   └── test/
│   └── pom.xml
│
├── docs/
│   └── images/
│       ├── sentinelpay-banner.png
│       ├── dashboard.png
│       ├── payment.png
│       └── integrity-verification.png
│
├── .gitignore
└── README.md
```

---

## ⚙️ Getting Started

Follow these instructions to run SentinelPay locally.

### Prerequisites

Install the following:

- Java 21 or later
- Node.js and npm
- Maven
- MySQL
- Git

### 1. Clone the Repository

```bash
git clone <YOUR_GITHUB_REPOSITORY_URL>
```

```bash
cd SentinelPay
```

### 2. Configure MySQL

Create the database:

```sql
CREATE DATABASE sentinelpay;
```

Configure your database connection in the backend application.

Example:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/sentinelpay
spring.datasource.username=YOUR_USERNAME
spring.datasource.password=YOUR_PASSWORD
```

Use environment variables or an untracked local configuration file to manage credentials.

### 3. Start the Backend

Navigate to the backend directory:

```bash
cd backend
```

Run the Spring Boot application:

```bash
mvn spring-boot:run
```

Backend URL:

```text
http://localhost:8080
```

### 4. Start the Frontend

Open another terminal and navigate to the frontend:

```bash
cd frontend
```

Install dependencies:

```bash
npm install
```

Start the development server:

```bash
npm run dev
```

Frontend URL:

```text
http://localhost:5173
```

---

## 🧪 API Testing with Postman

SentinelPay APIs can be tested using Postman.

### Testing Workflow

1. Register a new user.
2. Login using valid credentials.
3. Receive the JWT authentication token.
4. Add the token to the Authorization header.
5. Create a financial transaction.
6. Retrieve transaction history.
7. Verify transaction integrity.
8. Modify a test transaction record directly in the database.
9. Run verification again and observe the hash mismatch.

Example Authorization header:

```http
Authorization: Bearer YOUR_JWT_TOKEN
```

This testing workflow demonstrates the application's authentication, transaction processing, and integrity-verification capabilities.

---

## 🔒 Security Considerations

SentinelPay incorporates multiple security practices:

- Passwords should never be stored in plaintext.
- JWT provides authenticated API access.
- Spring Security protects restricted endpoints.
- Input validation helps prevent invalid requests.
- Sensitive credentials must remain outside version control.
- CORS should be configured for trusted frontend origins.
- SHA-256 is used for integrity fingerprinting.

### Important Security Limitation

SHA-256 hashing alone does not guarantee absolute immutability.

If an attacker can modify both the transaction record and its corresponding stored hash, the system may not detect the modification.

For stronger protection, future implementations can introduce:

- HMAC-based integrity verification with a securely managed secret.
- Digital signatures.
- Independently protected integrity logs.
- Append-only audit storage.
- External integrity checkpoints.
- Blockchain-based audit snapshots.

SentinelPay is a working prototype demonstrating an additional integrity-verification layer, not a certified banking security system.

---

## 🔗 Why Not Just Use Blockchain?

SentinelPay explores an alternative to replacing existing database infrastructure with blockchain.

Financial institutions already operate established:

- Transaction databases.
- Payment processing systems.
- Banking infrastructure.
- Internal APIs.
- Data management workflows.

Replacing these systems with blockchain can introduce architectural complexity and additional operational requirements.

SentinelPay instead introduces a cryptographic verification layer on top of an existing database-driven architecture.

### Traditional Approach

```text
Application
     |
     v
Database
     |
     v
Transaction Stored
```

### SentinelPay Approach

```text
Application
     |
     v
Database
     |
     v
Transaction Stored
     |
     v
SHA-256 Fingerprint
     |
     v
Integrity Record
     |
     v
Verification Layer
     |
     v
Possible Tamper Detection
```

Blockchain concepts can be incorporated in future versions to strengthen auditability and independent integrity verification.

---

## 🎯 Target Applications

SentinelPay can be extended for organizations that maintain sensitive financial transaction records.

- 🏦 Banks
- 💳 Fintech Companies
- 🏢 Non-Banking Financial Companies (NBFCs)
- 🛡️ Insurance Companies
- 💰 Payment Platforms
- 📊 Financial Service Providers

---

## 🌍 Sustainable Development Goals (SDGs)

SentinelPay aligns with the following United Nations Sustainable Development Goals.

### SDG 8 — Decent Work and Economic Growth

Supports the development of secure and trustworthy digital financial infrastructure.

### SDG 9 — Industry, Innovation and Infrastructure

Demonstrates the application of cryptography and modern backend technologies to strengthen digital financial systems.

---

## 🚀 Future Enhancements

Potential improvements for future versions include:

| Enhancement | Purpose |
|---|---|
| 🔗 Blockchain Integration | Immutable audit snapshots |
| 📜 Distributed Integrity Logs | Independently protected audit records |
| 🚨 Real-Time Alerts | Notify administrators about possible tampering |
| 📧 Email/SMS Notifications | Security notifications |
| 📊 Advanced Dashboard | Visualize transaction integrity |
| 🤖 AI Anomaly Detection | Identify unusual transaction patterns |
| 🔐 Digital Signatures | Stronger authenticity verification |
| 🧾 Complete Audit Trails | Track transaction changes |
| ☁️ Cloud Deployment | Deploy the application to cloud infrastructure |
| 📈 Enterprise Monitoring | Monitor application health and security |
| 🔑 Role-Based Access Control | Manage user and administrator permissions |
| 🗃️ Database Audit Logging | Maintain additional database activity records |

---

## 🏆 Hackathon Project

SentinelPay was developed as a software-based fintech security prototype focusing on:

- Financial transaction security.
- Cryptographic integrity verification.
- Backend engineering.
- Database security.
- Authentication and authorization.
- Tamper detection.

The project demonstrates how conventional database-driven financial applications can be strengthened with a dedicated cryptographic integrity-verification layer.

---

## 👥 Team

Built with ❤️ by:

| Team Member |
|---|
| Pranesh |
| Yamuna Rani |
| Elakkeya |
| Deva Prasanna |

---

## 📌 Project Information

| Category | Details |
|---|---|
| Project Name | SentinelPay |
| Domain | FinTech / Cybersecurity |
| Project Type | Software-Based Prototype |
| Current Status | Working Prototype |
| Frontend | React + Vite |
| Backend | Java + Spring Boot |
| Database | MySQL |
| Security | SHA-256 + JWT |
| API Architecture | RESTful APIs |

---

## ⭐ Support

If you find SentinelPay interesting, consider giving this repository a ⭐ on GitHub.

Your support helps encourage further development and innovation.

---

<p align="center">
  <strong>🔐 SentinelPay</strong>
  <br>
  Verify the Transaction. Protect the Integrity. Build Trust.
</p>
