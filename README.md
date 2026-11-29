# REX Storefront
### Order & Inventory Management System

A full-stack e-commerce application for a fictional premium electronics brand, built with Java, Spring Boot and a relational database.

The application brings together product management, inventory control, shopping carts, order processing, secure payments and administrative operations, with particular attention to transactional consistency and concurrent operations.

<p align="left">
  <a href="https://rex-storefront-frontend.pages.dev">**Live Application ↗**</a>
  &nbsp; · &nbsp;
  <a href="https://github.com/Devencloud/rex-storefront-frontend">**Frontend Repository ↗**</a>
</p>

<p align="left">
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white" />
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white" />
  <img src="https://img.shields.io/badge/Docker-Containerized-2496ED?logo=docker&logoColor=white" />
  <img src="https://img.shields.io/badge/Razorpay-Payment%20Integration-0C2451" />
</p>

---

## Overview

REX Storefront simulates an online electronics store offering six premium products.

Customers can browse the catalogue, create accounts, manage their shopping carts, place orders and complete payments through Razorpay. Administrators have access to product inventory, customer information, order management and sales information.

Beyond the standard e-commerce functionality, the system addresses several important backend engineering challenges:

- Maintaining inventory consistency when multiple customers compete for the same stock.
- Handling database transactions alongside external payment gateway operations.
- Preventing duplicate orders and repeated webhook processing.
- Managing competing order-state transitions safely.
- Handling payment expiry, inventory release and late-payment refunds.

## Application Architecture

The application uses a layered architecture within a single Spring Boot deployment, with separate modules for authentication, products, cart, orders, payments and administration.

```mermaid
flowchart TB
    A[Frontend Application] --> B[Spring Boot Application]

    B --> C[Controllers]
    C --> D[Service Layer]

    D --> E[Authentication & Security]
    D --> F[Product Management]
    D --> G[Cart Management]
    D --> H[Order Management]
    D --> I[Payment Processing]
    D --> J[Administration]

    E --> K[(Relational Database)]
    F --> K
    G --> K
    H --> K
    I --> K
    J --> K

    I <--> L[Razorpay API]
    M[Scheduled Jobs] --> H
    M --> I
```

## Key Features

### Customer Operations

| Feature | Description |
|---|---|
| Authentication | Registration, login and JWT-based authentication |
| Product Catalogue | Browse products and view product details |
| Shopping Cart | Add, update and remove cart items |
| Order Placement | Select cart items and create orders |
| Payments | Razorpay checkout and server-side verification |
| Order Tracking | View order history and individual order details |
| Cancellation | Cancel eligible pending orders |

### Administration

- View and manage product inventory.
- Update product prices and stock.
- Activate or deactivate products.
- View registered customers.
- View and manage customer orders.
- Update order fulfilment status.
- View sales information and product-wise sales.

---

## Engineering & System Design

### 1. Concurrency-Safe Inventory Management

One of the central challenges is preventing overselling when multiple customers attempt to purchase the last available unit of a product.

A conventional read-check-update approach is vulnerable to race conditions because multiple transactions can read the same available stock before either transaction updates it.

The application uses a conditional SQL update instead:

```sql
UPDATE products
SET stock = stock - :quantity
WHERE id = :id
  AND active = true
  AND stock >= :quantity;
```

The database performs the stock check and decrement as one atomic operation. The affected-row count determines whether the reservation succeeded.

**Transaction guarantees:**

- Stock reservation and order creation happen within the same database transaction.
- If any selected product cannot be reserved, all stock updates are rolled back.
- Products are processed in a consistent ID order to reduce deadlock risk.
- Database constraints prevent negative inventory.
- Stock is released only when a pending order successfully transitions to a terminal unpaid state.

### 2. Concurrent Order Placement — Integration Testing

The inventory mechanism is verified through an automated integration test using JUnit 5, Spring Boot Testcontainers and an actual MySQL 8.0.42 instance.

The test simulates ten different customers attempting to purchase the same product simultaneously, with only one unit available.

A `CountDownLatch` synchronizes ten Java threads so they begin their order-placement attempts together.

**Test scenario and assertions:**

| Metric | Expected result |
|---|---:|
| Concurrent customers | 10 |
| Available stock | 1 |
| Successful orders | 1 |
| Out-of-stock failures | 9 |
| Orders created | 1 |
| Final stock | 0 |
| Razorpay client invocations | 1 |

The test also verifies that only the successful transaction reaches the Razorpay client. The Razorpay client itself is mocked in this test, isolating the inventory concurrency behavior.

Concurrency was additionally tested against the deployed backend.

### 3. Transaction Management & External API Calls

Database transactions and external HTTP operations are deliberately separated.

During order placement:

```text
DATABASE TRANSACTION
       |
       |-- Reserve product stock
       |-- Create pending order
       |-- Create order items
       |
       v
    COMMIT
       |
       v
RAZORPAY API CALL
       |
       |-- Create Razorpay order
       |-- Retrieve Razorpay order ID
       |
       v
SAVE PAYMENT REFERENCE
```

This prevents a database transaction from remaining open while waiting for an external payment gateway response.

The implementation also handles uncertain external API outcomes. If a Razorpay request times out, the pending order is retained rather than immediately releasing its reserved stock. A subsequent retry can look up an existing Razorpay order using its receipt.

### 4. Idempotent Order Placement

The order-placement API accepts an `Idempotency-Key` header.

A database unique constraint on the combination of user ID and idempotency key ensures that duplicate requests cannot create multiple orders.

The implementation handles both:

- Repeated requests using an already-processed idempotency key.
- Simultaneous requests using the same key.

An existing pending order is reused, including recovery of its Razorpay order reference when the earlier external request had an uncertain outcome.

### 5. Race-Safe Order Lifecycle

Order transitions use conditional database updates rather than relying on previously loaded entity states.

For example, payment confirmation, cancellation and expiry may compete to change the same `PENDING_PAYMENT` order.

A compare-and-set operation ensures that only one operation can successfully transition the order.

Stock release is performed in the same transaction as the successful cancellation or expiry transition. Consequently, competing operations cannot independently release the same reserved inventory.

### 6. Razorpay Payment Integration

The application integrates Razorpay for online payment processing.

The payment flow:

1. Customer places an order.
2. Backend reserves inventory and creates a pending order.
3. Backend creates a Razorpay order.
4. Frontend opens Razorpay Checkout.
5. Customer completes payment.
6. Backend verifies the Razorpay payment signature.
7. Order transitions to `CONFIRMED`.

The backend verifies the relationship between the payment and the original Razorpay order. Payment success is never determined solely by a frontend response.

All monetary values are stored as integer paise using `BIGINT`, avoiding floating-point precision issues.

### 7. Webhook Verification & Idempotent Event Processing

The backend exposes a Razorpay webhook endpoint for server-to-server payment notifications.

Webhook processing includes:

- HMAC signature verification using the configured webhook secret.
- Handling of `payment.captured` events.
- Handling of `payment.failed` events.
- Duplicate event detection using Razorpay event IDs.
- Database-backed idempotency.

Webhook event IDs are protected by a unique database constraint.

The application records the event before applying its business effects, within the same database transaction. If processing fails, both the event record and associated database changes roll back together.

This allows duplicate webhook deliveries to be safely acknowledged without repeating the underlying business operation.

### 8. Order Expiration & Refund Processing

Pending orders have a configurable ten-minute payment window.

A scheduled background job identifies overdue orders and attempts to transition them to `EXPIRED`. Reserved inventory is released only when that transition succeeds.

The application also implements late-payment handling.

When a payment succeeds after its associated order has already expired or been cancelled:

- The order is not revived.
- A refund record is created with `PENDING` status.
- A separate scheduled job processes pending refunds through the Razorpay Refund API.
- Successful refunds are marked `PROCESSED`.
- Clearly rejected requests are marked `FAILED`.
- Requests with uncertain outcomes remain pending for retry.

Refund records have a unique constraint on the Razorpay payment ID, preventing multiple refund records for the same payment.

---

## Order Lifecycle

The application uses a single order-status field to represent both payment and fulfilment progression.

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT

    PENDING_PAYMENT --> CONFIRMED: Payment verified
    PENDING_PAYMENT --> EXPIRED: Payment window elapsed
    PENDING_PAYMENT --> CANCELLED: Customer cancellation

    CONFIRMED --> PROCESSING: Admin processing
    PROCESSING --> SHIPPED: Shipment
    SHIPPED --> DELIVERED: Delivery

    EXPIRED --> [*]
    CANCELLED --> [*]
    DELIVERED --> [*]
```

The transition logic coordinates payment confirmation, inventory reservation and stock release to maintain a consistent order lifecycle.

## Technology Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Backend Framework | Spring Boot 4.2.0 |
| Security | Spring Security, JWT, BCrypt |
| Persistence | Spring Data JPA, Hibernate |
| Database | MySQL-compatible TiDB Cloud |
| Payment Gateway | Razorpay |
| Containerization | Docker |
| Deployment | Render |
| Frontend Hosting | Cloudflare Pages |
| Automated Testing | JUnit 5, Testcontainers |
| Build Tool | Maven |

## Deployment Architecture

The application is deployed using Docker, with the frontend, backend and database hosted independently.

```mermaid
flowchart TB
    U[Customer] --> CF[Cloudflare Pages]
    CF --> R[Render - Spring Boot API]

    R <--> DB[(TiDB Cloud)]

    R <--> RP[Razorpay]

    RP -->|Payment Webhooks| R
```

| Component | Platform |
|---|---|
| Frontend | Cloudflare Pages |
| Backend | Render |
| Application Runtime | Docker |
| Relational Database | TiDB Cloud |
| Payment Processing | Razorpay |

The backend Dockerfile uses a multi-stage build: Maven compiles the application using Java 21, and the resulting JAR runs in a Java 21 runtime image.

Production configuration uses environment variables for database credentials, JWT signing secrets and Razorpay credentials.

---

## Project Repositories

| Component | Repository |
|---|---|
| Backend | This repository |
| Frontend | [rex-storefront-frontend](https://github.com/Devencloud/rex-storefront-frontend) |
| Live Application | [REX Storefront](https://rex-storefront-frontend.pages.dev) |

---

<div align="center">

  <h2>REX Storefront</h2>
  <p><strong>Order & Inventory Management System</strong></p>

  <p>
    A full-stack e-commerce application built with Java and Spring Boot,
    featuring reliable order processing and inventory management.
  </p>

  <br/>

  <sub>Designed and developed with a focus on practical software engineering.</sub>

</div>
