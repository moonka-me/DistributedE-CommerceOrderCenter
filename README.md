# Distributed E-Commerce Order Center

Reusable minimal order-service scaffold for new order-domain projects.

## What This Baseline Provides

This repository is being shaped into a small but production-oriented order module baseline. The core order flow is intentionally stable:

```text
create order -> deduct inventory -> lock coupon -> save local message -> publish payment message
payment callback -> state transition -> publish fulfillment message
cancel / timeout close / refund -> unified state-machine flow
```

Business-specific behavior should be added through strategy and event extensions instead of editing the main order flow.

## Modules

- `order-common`: shared result model, exception, paging, data permission context, idempotency, state machine, reliable-message contracts.
- `order-service`: order master/item/log/local-message model, order workflow, business strategies, event handlers, compensation jobs.
- `payment-service`: payment callback validation, idempotency, order notification manager.
- `inventory-service`: inventory demo service.
- `order-gateway`: gateway route baseline.
- `sql/init.sql`: MySQL bootstrap schema.

## Core Tables

- `t_order`: order master table.
- `t_order_item`: order item table.
- `t_order_log`: order operation/state-transition log.
- `t_local_msg`: local reliable message table.
- `t_order_archive`: history order archive table for long-term storage expansion.

## Fixed Components

- `OrderStateMachine`: all order status transitions are controlled by explicit rules.
- `IdempotentService`: Redis-backed idempotency helper for create/pay/cancel/refund flows.
- `ReliableMessageSender`: writes local messages and delegates delivery to `MessagePublisher`.
- `MessagePublisher`: middleware adapter interface. Default implementation logs messages; `StreamBridgeMessagePublisher` can publish through Spring Cloud Stream.
- `BaseService`: list/count/page helpers with tenant/user data-permission filtering.
- `DataPermissionFilter`: reads `X-Tenant-Id` and `X-User-Id` into request-local data scope.
- `OrderCompensationJob`: closes timeout pending orders and retries failed local messages.
- `@OrderTx`: common transaction annotation using rollback-for-all-exceptions.

## Extension Points

Business extensions:

- Implement `OrderBizStrategy` for presale, group-buy, flash-sale, virtual goods, etc.
- Keep `OrderServiceImpl#createOrder` unchanged; strategy hooks run before and after the fixed order creation flow.

Event extensions:

- Implement `OrderEventHandler` for audit, notification, fulfillment, metrics, or custom outbox handling.
- The default handler stores and publishes reliable messages.

Middleware extensions:

- Implement `MessagePublisher` to replace logging with RocketMQ, Kafka, RabbitMQ, or another broker.
- Switch `order.message.publisher=stream` to use Spring Cloud Stream when a binder is configured.

Dependency fallback:

- `order.dependency.inventory.fail-open=false` keeps stock deduction fail-fast by default.
- `order.dependency.inventory.base-url` points the order service at the inventory adapter endpoint.
- `order.dependency.coupon.fail-open=true` lets the baseline run without a coupon service.
- `order.dependency.coupon.base-url` points the order service at the coupon adapter endpoint when one exists.

Storage extensions:

- Keep logical table names in business code.
- Enable `application-sharding.yml` as a starting point for ShardingSphere table sharding.
- Archive completed historical orders through `OrderArchiveManager`.

Traffic protection:

- Default configs keep Sentinel disabled for local scaffold startup.
- Enable `application-sentinel.yml` in `order-service` and `order-gateway` when a Sentinel dashboard/rule source is available.
- Gateway sample rules protect order and payment routes; service sample config shows flow/degrade rule data IDs.

## Local Run

Start infrastructure:

```bash
docker compose up -d mysql redis
```

Initialize schema:

```bash
mysql -uroot -proot < sql/init.sql
```

Run services:

```bash
mvn -pl order-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl order-gateway spring-boot:run
```

Default `order-service` config disables Nacos, Seata, Sentinel, and external MQ so the scaffold can start locally first. Enable those components explicitly when the environment is ready.

## Useful APIs

- `POST /api/order/create`
- `GET /api/order/{orderNo}`
- `GET /api/order?pageNo=1&pageSize=20`
- `POST /api/order/{orderNo}/pay-success`
- `POST /api/order/{orderNo}/cancel?requestId=...`
- `POST /api/order/{orderNo}/refund/apply`
- `POST /api/order/{orderNo}/refund/success`
- `POST /api/payment/callback`

## Validation

Run all tests:

```bash
mvn test
```

The current tests execute:

- order state-machine legal/illegal transitions.
- data-permission context lifecycle.
- order create -> pay -> refund flow.
- duplicate create request idempotency.
- inventory pre-deduct, confirm, rollback, lock failure and validation.
- payment callback success, duplicate callback, failed notification retry, invalid signature and non-success status.
- dependency fail-open and fail-fast behavior for inventory/coupon managers.

## Current Production Gaps

The baseline now has the core structure, but these items still need hardening before calling it fully production-ready:

- Real MQ binder configuration and broker-level retry/dead-letter policy.
- A concrete coupon-service module; the order-side coupon adapter contract is already present.
- Runtime Sentinel dashboard/Nacos rule deployment for real environments.
- More integration tests around Redis/MySQL and concurrent idempotency.
