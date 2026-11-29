# REX Storefront

### A backend-focused e-commerce system built with Java & Spring Boot

A transactional e-commerce application designed to handle real-world backend challenges involving concurrent inventory operations, payment processing, transaction management, and order lifecycle consistency.

<p align="left">
  <a href="https://rex-storefront-frontend.pages.dev/admin/orders"><strong>Live Application ↗</strong></a>
  &nbsp; · &nbsp;
  <a href="https://github.com/Devencloud/rex-storefront-frontend">Frontend Repository ↗</a>
</p>

<p align="left">
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white" />
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white" />
  <img src="https://img.shields.io/badge/Docker-Containerized-2496ED?logo=docker&logoColor=white" />
  <img src="https://img.shields.io/badge/Razorpay-Payments-0C2451" />
</p>

---

## Overview

REX Storefront is a fictional premium electronics store where customers can browse products, manage shopping carts, place orders, and complete payments through Razorpay.

The project goes beyond basic CRUD operations. Its primary focus is building a reliable transactional backend that handles concurrent requests, maintains inventory consistency, verifies payments securely, and manages order state transitions safely.

The system is built as a modular Spring Boot application with a relational database, external payment gateway integration, scheduled background jobs, and Docker-based deployment.

## Architecture

The application follows a layered architecture with clearly separated responsibilities.

```mermaid
flowchart TB
    A[Frontend Application] --> B[Spring Boot Backend]

    B --> C[Controllers]
    C --> D[Service Layer]

    D --> E[Authentication & Security]
    D --> F[Product & Cart]
    D --> G[Order Management]
    D --> H[Payment & Webhooks]
    D --> I[Admin Operations]

    E --> J[(Relational Database)]
    F --> J
    G --> J
    H --> J
    I --> J

    H <--> K[Razorpay API]

    L[Scheduled Jobs] --> G
    L --> H
```

**Deployment architecture**

```mermaid
flowchart LR
    A[Customer] --> B[Cloudflare Pages]
    B --> C[Render - Spring Boot]
    C --> D[(TiDB Cloud)]
    C <--> E[Razorpay]
    E -->|Webhooks| C
```

The backend is deployed as a Docker container, while the database is hosted separately.

## Engineering Highlights

The core of this project is the engineering behind the following problems.

### 1. Concurrency-Safe Inventory Management

One of the most important requirements is preventing overselling when multiple customers attempt to purchase the last available unit simultaneously.

Instead of using a traditional read-check-update approach, inventory reservation uses a conditional SQL update:

```sql
UPDATE products
SET stock = stock - :quantity
WHERE id = :id
  AND active = true
  AND stock >= :quantity;
```

The affected-row count determines whether the reservation succeeds.

- Stock reservation and order creation happen within a single database transaction.
- If any product cannot be reserved, the entire transaction rolls back.
- Multiple products are processed in a consistent order.
- Stock release is tied to successful order-state transitions.

This ensures that concurrent purchase attempts cannot reserve the same inventory.

### 2. Automated Concurrency Testing

The inventory reservation logic is verified using an automated integration test with **JUnit 5, Testcontainers and a real MySQL instance**.

The test simulates ten different customers attempting to purchase the same product simultaneously when only one unit remains.

A `CountDownLatch` synchronizes the threads so they begin their order-placement attempts together.

| Test scenario | Expected result |
|---|---:|
| Concurrent buyers | 10 |
| Available stock | 1 |
| Successful orders | 1 |
| Out-of-stock responses | 9 |
| Final inventory | 0 |

The test also verifies that only one order reaches the Razorpay order-creation step.

Concurrency has additionally been tested against the deployed backend.

### 3. Transaction Management Around External APIs

External API calls should not unnecessarily extend database transaction lifetimes.

The order-placement process deliberately separates database operations from Razorpay communication.

```text
TRANSACTION 1
    |
    |-- Reserve inventory
    |-- Create pending order
    |-- Create order items
    |
    COMMIT
    |
    v
RAZORPAY API CALL
    |
    |-- Create Razorpay order
    |-- Associate Razorpay order ID
    |
    v
RETURN RESPONSE
```

The stock reservation and order creation remain atomic, while the external payment API call happens outside the database transaction.

### 4. Idempotency and Race-Safe Order Transitions

The system accounts for duplicate requests and competing operations.

**Idempotent order placement**
- Uses an `Idempotency-Key` supplied by the client.
- Enforces uniqueness at the database level.
- Handles simultaneous requests using the same key.
- Prevents duplicate order creation and repeated stock reservation.

**Compare-and-set order transitions**

Order state changes use conditional database updates rather than relying on previously read entity states.

This protects against competing operations such as payment confirmation, cancellation, and automatic expiry.

Only one valid transition can win when multiple operations compete to change the same pending order.

### 5. Razorpay Payment Integration

The application integrates Razorpay for payment collection and server-side payment verification.

The payment flow:

1. Customer places an order.
2. Backend reserves stock and creates a pending order.
3. Backend creates a Razorpay order.
4. Frontend opens Razorpay Checkout.
5. Customer completes payment.
6. Backend verifies the payment signature.
7. The order is confirmed only after successful server-side verification.

The application also supports payment retries within the configured payment window.

### 6. Webhook Processing and Duplicate Event Protection

The backend handles Razorpay webhooks independently of the frontend payment-verification flow.

Webhook processing includes:

- HMAC signature verification.
- Payment event handling.
- Database-backed duplicate event detection.
- Idempotent event processing.

Webhook event IDs have a unique database constraint.

The event is recorded before its associated business operation, within the same database transaction. If processing fails, both changes roll back together.

This allows Razorpay to safely retry webhook delivery without applying the same event twice.

### 7. Automated Order Expiration and Refund Processing

Pending orders have a configurable payment window.

A scheduled job identifies overdue orders, transitions them to `EXPIRED`, and releases their reserved inventory.

The application also implements late-payment handling.

If a successful payment arrives after an order has expired or been cancelled:

- The order is not revived.
- A refund record is created.
- A scheduled job processes pending refunds through the Razorpay API.
- Refund outcomes are recorded in the database.
- Retryable failures remain pending for another attempt.

This keeps payment processing and refund execution separate from the main order transaction.

## Order Lifecycle

The application maintains a single order-status lifecycle.

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT

    PENDING_PAYMENT --> CONFIRMED: Payment verified
    PENDING_PAYMENT --> EXPIRED: Payment window elapsed
    PENDING_PAYMENT --> CANCELLED: Customer cancels

    CONFIRMED --> PROCESSING: Admin starts processing
    PROCESSING --> SHIPPED: Order shipped
    SHIPPED --> DELIVERED: Order delivered

    EXPIRED --> [*]
    CANCELLED --> [*]
    DELIVERED --> [*]
```

Inventory reservation, payment confirmation, cancellation, and expiry are coordinated with these state transitions to maintain consistency.

## Features

| Customer | Administration |
|---|---|
| Registration and login | Product management |
| JWT authentication | Inventory management |
| Browse product catalogue | Order management |
| Shopping cart | Order status updates |
| Place orders | User management |
| Razorpay checkout | Sales overview |
| Payment verification | Administrative access control |
| Order history | |

## Technology Stack

| Category | Technologies |
|---|---|
| Language | Java 21 |
| Backend Framework | Spring Boot |
| Security | Spring Security, JWT, BCrypt |
| Persistence | Spring Data JPA, Hibernate |
| Database | MySQL-compatible TiDB Cloud |
| Payments | Razorpay |
| Containerization | Docker |
| Deployment | Render |
| Testing | JUnit 5, Testcontainers |
| Build Tool | Maven |

## Deployment

The application is deployed using Docker.

- **Frontend:** Cloudflare Pages
- **Backend:** Render
- **Database:** TiDB Cloud
- **Payments:** Razorpay

The production backend uses environment-based configuration for database credentials, JWT signing secrets, and Razorpay credentials.

## Running Tests

The project includes automated integration testing with Testcontainers.

Run the test suite using:

```bash
./mvnw test
```

Docker must be running for the MySQL Testcontainers integration test.

---

## Project Links

- **Live Application:** https://rex-storefront-frontend.pages.dev
- **Frontend Source Code:** https://github.com/Devencloud/rex-storefront-frontend

---

<p align="center">
  <strong>Built with Java, Spring Boot and a focus on backend engineering.</strong>
</p>
