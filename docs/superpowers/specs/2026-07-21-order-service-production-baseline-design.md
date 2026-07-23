# Order Service Production Baseline Design

Date: 2026-07-21

Status: Approach B approved; detailed design pending user review

## 1. Purpose

Turn the current repository into a reusable minimum order-service baseline. A new
project should be able to copy the repository, adjust product-specific fields and
business rules, and keep the order command flow, state machine, idempotency,
outbox, permissions, and operational recovery unchanged.

The baseline must be small enough to understand, but correctness is not optional.
In particular, retries, process crashes, duplicate broker delivery, and concurrent
state changes must not create duplicate orders, release another order's stock, or
acknowledge a payment that was not applied.

## 2. Scope

### 2.1 Included

- Normalized order master, item, operation log, and local outbox tables.
- A closed order state machine for create, payment, cancel, timeout, delivery,
  completion, full refund, and create failure.
- Durable API idempotency backed by database uniqueness, with Redis used only as
  a concurrency accelerator.
- Idempotent inventory reservation, confirmation, release, and restock by order.
- A concrete coupon service with idempotent lock, consume, and release commands.
- Transactional outbox delivery with multi-node claiming, retry, and dead-letter
  state.
- Unified result, validation, exception, trace, transaction, paging, and data
  permission infrastructure.
- Strategy and event extension points that do not require edits to the fixed order
  command flow.
- Timeout, stale-create, resource-expiry, and outbox compensation jobs.
- Unit, integration, concurrency, and local smoke verification.
- Optional Sentinel, Nacos, ShardingSphere, and message-transport adapters that
  are selected through configuration.

### 2.2 Explicit non-goals

- Implementing a real payment gateway or fulfillment system.
- Partial refunds and post-delivery after-sales. The baseline supports one full
  refund before shipment. Projects that need partial refunds should add a refund
  aggregate rather than overloading order status.
- A complete user authentication system. The baseline defines a trusted data-scope
  integration point and a development resolver; production projects plug in their
  authenticated principal.
- A production sharding topology. The baseline keeps logical table access stable
  and supplies a verified sample profile.
- Exactly-once message transport. The contract is at-least-once delivery with
  idempotent consumers.

## 3. Main Architecture Decision

Use an orchestrated saga for order creation and a transactional outbox for all
state-driven cross-service effects.

Order creation uses two short local transactions around idempotent remote
reservations:

```mermaid
sequenceDiagram
    participant Client
    participant Order
    participant DB as Order DB
    participant Inventory
    participant Coupon
    participant Outbox

    Client->>Order: create(requestId, items, couponId)
    Order->>DB: T1 insert CREATING order/items/log
    Order->>Inventory: reserve(orderNo, items)
    Order->>Coupon: lock(orderNo, couponId)
    Order->>DB: T2 CREATING -> PENDING and insert ORDER_CREATED outbox
    DB-->>Outbox: committed message
    Outbox-->>Order: publish payment event after commit
    Order-->>Client: PENDING order
```

Payment, cancel, timeout, delivery, completion, and refund commands do not call
remote services inside the order database transaction. Each command atomically
performs a conditional state transition, appends an operation log, and inserts one
or more outbox messages. Consumers apply resource changes idempotently.

This boundary prevents a local rollback from pretending that an HTTP or broker
side effect was rolled back.

## 4. Module Boundaries

### 4.1 `order-common`

Owns infrastructure contracts only:

- `Result`, error codes, common exceptions, and web exception auto-configuration.
- `PageQuery`, `PageResult`, `BaseService`, and data-scope contracts.
- `OrderTx` and trace/MDC support.
- Idempotency lock interface and Redis implementation.
- State-machine primitives and message envelope contracts.
- Shared internal command DTOs used between services.

It must not depend on order-service mappers or domain services.

### 4.2 `order-service`

Owns the order aggregate and orchestration:

- Controllers validate transport input and delegate only.
- Services orchestrate commands and idempotency.
- A transactional command manager owns state changes, logs, and outbox inserts.
- External calls remain behind `InventoryManager`, `CouponManager`, and other
  manager ports.
- Strategies calculate and validate business-specific create behavior.
- Event handlers add outbox message specifications, not remote side effects.

### 4.3 `inventory-service`

Owns inventory totals and per-order reservations. Every mutating endpoint requires
`tenantId`, `orderNo`, `requestId`, and item data where applicable. Repeated calls
with the same semantic command return the previous result without changing stock.

### 4.4 `coupon-service`

New module on port 8084. It owns user coupons and per-order locks. No coupon is a
valid create case; if a coupon ID is provided, dependency failure is fail-closed.

### 4.5 `payment-service`

Verifies callback signatures, passes the signed payment amount to order-service,
parses `Result`, and retries when order-service did not accept the transition. It
must never mark a callback successful merely because the HTTP status was 2xx.

### 4.6 `order-gateway`

Routes all services, applies optional Sentinel rules, strips untrusted scope
headers, and forwards scope produced by the project's authentication integration.
Direct service ports remain an internal deployment concern.

## 5. Order Data Model

The four order-core tables remain the reusable minimum. The existing
`t_order_archive` table remains an optional storage adapter table.

### 5.1 `t_order`

Keep the existing audit fields and use these domain fields:

- `order_id`, `tenant_id`, `order_no`, `user_id`, `channel`.
- `create_request_id` and `request_hash` for durable create idempotency.
- `coupon_id` nullable.
- `total_amount`, `discount_amount`, and `pay_amount`.
- `status`, `payment_no`, `pay_expire_time`, and `close_reason`.
- `address`, `remark`, `version`, timestamps, and logical delete fields.

Remove master-level `product_id` and `quantity`. They prevent a normal order from
containing multiple items and duplicate data already owned by `t_order_item`.

Required unique keys:

- `(tenant_id, order_no)`.
- `(tenant_id, user_id, channel, create_request_id)`.
- `(tenant_id, payment_no)` where `payment_no` is non-null.

### 5.2 `t_order_item`

- `item_id`, `tenant_id`, `user_id`, `order_id`, `order_no`, and `line_no`.
- `product_id`, product-name snapshot, quantity, sale price, and pay amount.
- Audit and logical delete fields.
- Unique `(tenant_id, order_no, line_no)`.

The create API accepts 1 to 100 items. The default strategy calculates total
amount from item prices and quantities; it does not trust a client-supplied order
total.

### 5.3 `t_order_log`

Add `user_id` and `request_id`, and use a unique key on
`(tenant_id, order_no, event, request_id)`. This is the durable idempotency record
for state-changing commands. The row stores from/to state, operator, remark, and
trace ID.

### 5.4 `t_local_msg`

Add the fields needed for a real outbox worker:

- `message_id` and `dedup_key`, both unique.
- `aggregate_version`, copied from the order version at event creation.
- `msg_type`, `business_key`, `destination`, payload, and trace ID.
- Status: `INIT`, `SENDING`, `SENT`, `FAILED`, or `DEAD`.
- Retry count, next retry time, last error, sent time.
- `locked_by`, `locked_until`, and `version` for multi-node claiming.

The current unique key on `(msg_type, business_key)` is replaced by `dedup_key`.
This permits distinct legitimate events of the same type while suppressing a
duplicate command event.

## 6. Resource Data Models

### 6.1 Inventory reservation

Add `t_inventory_reservation` with a unique key on
`(tenant_id, order_no, product_id)`. It stores quantity, expiry, request hash, and
state: `RESERVED`, `CONFIRMED`, `RELEASED`, `RESTOCKED`, or `EXPIRED`.

Inventory operations are transactional and compare reservation state:

- Reserve decrements available stock and increments locked stock once.
- Confirm decrements locked stock once.
- Release restores available stock only from `RESERVED`.
- Restock restores available stock only from `CONFIRMED`.
- A duplicate command in its target state returns success.
- A duplicate with different product or quantity returns an idempotency conflict.

This prevents a retry for one order from consuming or releasing another order's
locked stock.

### 6.2 Coupon lock

Add a minimal `t_user_coupon` table with states `AVAILABLE`, `LOCKED`, `USED`, and
`EXPIRED`. The lock records order number, lock expiry, and update version.

- Lock conditionally changes `AVAILABLE -> LOCKED` for the same tenant and user.
- Consume changes `LOCKED -> USED` for the same order.
- Release changes `LOCKED -> AVAILABLE` for the same order.
- Repeated commands in the target state return success.

## 7. State Machine

Order status is changed only through a single state-machine-backed transactional
manager. Direct mapper status updates outside that manager are prohibited.

Core transitions:

| Current | Event | Next |
| --- | --- | --- |
| `CREATING` | `CREATE_SUCCESS` | `PENDING` |
| `CREATING` | `CREATE_FAIL` | `CREATE_FAILED` |
| `PENDING` | `PAY_SUCCESS` | `PAID` |
| `PENDING` | `CANCEL` | `CANCELLED` |
| `PENDING` | `TIMEOUT_CLOSE` | `CLOSED` |
| `PAID` | `DELIVER` | `SHIPPED` |
| `PAID` | `REFUND_APPLY` | `REFUNDING` |
| `REFUNDING` | `REFUND_SUCCESS` | `REFUNDED` |
| `REFUNDING` | `REFUND_FAIL` | `PAID` |
| `SHIPPED` | `COMPLETE` | `COMPLETED` |

The baseline refund is a full refund before shipment. Post-shipment after-sales is
a separate extension aggregate.

Every transition uses `WHERE order_no = ? AND status = ? AND version = ?` and
increments `version`. A zero-row update is resolved as one of:

- Same request already recorded: return its previous success result.
- Another legal command won: return a stable conflict error.
- Illegal transition: return a stable state-machine error.

If payment arrives after timeout close, record `PAYMENT_LATE_SUCCESS` in the order
log and outbox. The payment service accepts that callback and initiates/reports
compensating refund instead of losing the payment notification.

## 8. Idempotency Contract

Redis is not the source of truth.

### 8.1 Create

- Durable key: `(tenantId, userId, channel, createRequestId)` on `t_order`.
- Store a canonical request hash.
- Same key and same hash returns or resumes the existing order.
- Same key and a different hash returns an idempotency conflict.
- A `CREATING` order can be resumed by a client retry or the stale-create job.

### 8.2 State commands

- Durable key: `(tenantId, orderNo, event, requestId)` on `t_order_log`.
- Payment number also has a tenant-scoped unique constraint.
- Cancel, timeout, deliver, complete, refund apply, refund result, and late payment
  all carry request IDs.

### 8.3 Redis accelerator

- The lock value is an owner token, not the literal `PROCESSING`.
- Release uses compare-and-delete Lua so an expired owner cannot delete a newer
  lock.
- Success cache is written only after database commit.
- Redis failure may increase duplicate work but cannot violate correctness because
  database uniqueness and resource-state checks remain authoritative.

## 9. Command Flows

### 9.1 Create order

1. Resolve trusted tenant and user scope; validate and hash the request.
2. Select exactly one ordered `OrderBizStrategy` and calculate item/order amounts.
3. T1 inserts `CREATING` order, items, and `CREATE_START` log, or loads the durable
   duplicate.
4. Reserve all inventory items by order number.
5. Lock the optional coupon by order number. A missing coupon skips the adapter;
   an unavailable selected coupon fails closed.
6. T2 changes `CREATING -> PENDING`, appends a log, and inserts `ORDER_CREATED`.
7. The outbox worker publishes after commit. Client retries return the same order.
8. On failure, mark `CREATE_FAILED`, emit release commands, attempt immediate
   best-effort compensation, and rely on resource expiry as the final fallback.

### 9.2 Payment callback

1. Payment service verifies signature, freshness, status, and positive amount.
2. Order service verifies amount equals `pay_amount` and payment number uniqueness.
3. One local transaction changes `PENDING -> PAID`, logs the request, and inserts
   `PAYMENT_PAID`.
4. Inventory and coupon consumers confirm reservations idempotently. Fulfillment
   consumes the same event in a real project.
5. Payment service marks callback success only after parsing a successful `Result`.

### 9.3 Cancel and timeout

One local transaction changes state and inserts `ORDER_CANCELLED` or
`ORDER_CLOSED`. Inventory and coupon consumers release reservations. The timeout
job processes each candidate in an independent transaction so one conflict does
not roll back an entire batch.

### 9.4 Refund

Refund apply validates a positive amount equal to the order pay amount, transitions
`PAID -> REFUNDING`, and emits `REFUND_REQUESTED`. Refund success or failure is a
separate idempotent callback. Success emits `REFUND_SUCCEEDED`; the default
inventory extension restocks confirmed stock once. Coupon restoration remains a
business strategy and is disabled by default.

## 10. Transactional Outbox

The sender inserts an outbox row in the caller's database transaction. The
after-commit callback is only a latency optimization; scheduled compensation is
the correctness mechanism.

Worker behavior:

1. Select due `INIT` or `FAILED` rows and expired `SENDING` rows. A row is eligible
   only when no lower aggregate version for the same business key remains unsent.
2. Claim each eligible row with a conditional update to `SENDING`, setting worker
   and lock expiry. Only the winning worker publishes it.
3. Publish a `MessageEnvelope` containing message ID, type, business key, tenant,
   timestamp, trace ID, and payload.
4. Treat a thrown exception or `StreamBridge.send(...) == false` as failure.
5. On success mark `SENT`. On failure apply exponential backoff with jitter.
6. After the configured maximum attempts mark `DEAD` and emit an error log/metric.
7. An operator method can requeue a dead message after the cause is fixed.

Broker delivery is at least once. Inventory and coupon reservation state is the
consumer idempotency boundary.

All order events use `orderNo` as the broker partition/order key. The outbox
eligibility rule prevents multiple workers from publishing later aggregate
versions first. A dead message blocks later messages for that order until it is
requeued or explicitly skipped by an audited operator action. Consumers still
treat an unexpected earlier state as retryable rather than as success.

`logging` transport is allowed only in the local development profile. A production
profile must fail startup unless a real transport is selected.

## 11. Permissions and Common Web Behavior

- Introduce `DataScopeProvider`; production projects adapt it to their authenticated
  principal. A header provider exists only for local development.
- User requests without tenant and user scope fail closed.
- Create commands obtain user ID and tenant ID from scope, not request JSON.
- MyBatis tenant and data-permission interceptors add tenant and user conditions
  to user-owned business-table reads and writes, including direct mapper calls.
  Order item and log rows carry `user_id` so this rule remains simple and
  indexable. Internal-only outbox rows are tenant-scoped.
- `BaseService` supplies list, count, get, and bounded page methods on top of the
  same enforced scope; it is not the only permission boundary.
- Internal jobs enter an explicit audited system scope; `ignoreDataPermission` is
  never inferred from a client header.
- Shared web auto-configuration handles body validation, parameter validation,
  unreadable JSON, business errors, dependency errors, and unknown exceptions.
- HTTP status and `Result.code` agree. Internal clients parse both.
- A trace filter puts a trace ID in MDC, response bodies, outbound calls, logs, and
  message envelopes.

## 12. Extension Rules

- A strategy is selected by business type/channel with deterministic ordering.
  Zero or multiple matches is an error.
- Strategy hooks may validate, price, and decorate an order-create context. They
  must not update order status directly.
- Domain event handlers may add outbox message specifications. They must not make
  remote calls inside the local order transaction.
- New order types such as presale, group-buy, flash-sale, and virtual goods add a
  strategy and event handlers; the command-service sequence remains unchanged.
- Message broker, cache, registry, and HTTP client implementations remain behind
  ports selected by configuration.

## 13. Resilience and Configuration

- Inventory and selected-coupon reservation are fail-closed.
- Query fallbacks may return a documented cached result; command fallbacks never
  report false success.
- HTTP managers use bounded connect/read timeouts and validate `Result` bodies.
- Sentinel gateway and service rules are opt-in profiles with concrete resource
  names. Rate-limit and circuit-break errors map to retryable response codes.
- Secrets, database credentials, service URLs, and signing keys use environment
  variables outside the local profile. The payment signing secret has no production
  default.
- Sharding and archive adapters use logical table names and are verified separately
  from the default single-database profile.

## 14. Compensation Jobs

- Stale create job resumes `CREATING` orders or marks them failed and releases
  resources after a bounded retry policy.
- Timeout job closes expired `PENDING` orders with conditional state transitions.
- Outbox job retries due and abandoned messages.
- Inventory and coupon expiry jobs release orphan reservations/locks after their
  expiry and only from the reservable state.
- Archive job moves eligible terminal orders through `OrderArchiveManager` in
  bounded, idempotent batches.

All jobs are multi-instance safe through unique keys and conditional updates, not
through an assumption that only one scheduler is running.

## 15. Verification Matrix

### 15.1 Unit tests

- Every legal and illegal state transition.
- Strategy selection, amount calculation, and request hashing.
- Redis owner-token acquire/release semantics.
- Manager response parsing, fail-close behavior, and timeout mapping.
- Outbox backoff, max retry, dead state, and `send == false` handling.
- Validation and exception-to-result mapping.

### 15.2 MySQL and Redis integration tests

Use MySQL 8 and Redis integration tests for behavior that H2 cannot prove:

- Twenty concurrent identical creates produce one order, one set of items, one
  inventory reservation, one coupon lock, and one logical outbox event.
- Same request ID with a different payload is rejected.
- Concurrent pay and timeout produce exactly one winning transition.
- Duplicate cancel/refund/payment callbacks do not duplicate logs, messages, or
  resource changes.
- Two outbox workers cannot claim the same message concurrently.
- Payment, cancel, and refund messages for one order publish in aggregate-version
  order even when two workers are active.
- An abandoned `SENDING` message becomes retryable after lock expiry.
- A crash after inventory reserve and before coupon/order finalization is repaired
  by stale-create/resource-expiry compensation.
- Missing scope and cross-tenant access are rejected.

### 15.3 Service and smoke tests

- Start MySQL, Redis, RocketMQ, and required services from Docker Compose.
- Execute create -> payment -> delivery -> completion.
- Execute create -> manual cancel.
- Execute create -> timeout close.
- Execute create -> payment -> refund apply -> refund success.
- Verify order, item, log, outbox, inventory reservation, and coupon states after
  each flow.
- Run the full Maven reactor and record module/test counts.

## 16. Implementation Sequence

1. Normalize contracts and SQL; add migration-compatible indexes and resource
   reservation tables.
2. Add failing tests for state machine, durable idempotency, and permission rules;
   implement common infrastructure.
3. Implement idempotent inventory reservations and the coupon-service module.
4. Split order orchestration from transactional command persistence and implement
   the fixed saga flows.
5. Harden outbox claiming, transports, retry, and compensation jobs.
6. Correct payment callback contracts and add delivery/refund completion commands.
7. Add integration/concurrency tests, Sentinel/sharding profiles, local smoke
   scripts, and accurate README instructions.
8. Run requirement-by-requirement audit and full verification before declaring the
   baseline complete.

## 17. Acceptance Criteria

The baseline is accepted only when:

- No order state is changed outside the state-machine command manager.
- Database uniqueness, not Redis TTL, proves API idempotency.
- No external call occurs inside the order state-change transaction.
- Every committed cross-service effect has an outbox record and a retry path.
- Inventory and coupon operations are scoped to an order and are repeat-safe.
- Missing or spoofable client scope cannot produce an unrestricted query.
- All fixed flows and failure races in the verification matrix pass.
- Local run documentation matches a verified startup and smoke flow.
- The README clearly separates local-development adapters from production-required
  configuration.
