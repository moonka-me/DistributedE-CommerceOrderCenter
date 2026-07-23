# Reusable Order Service Production Baseline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Build a reusable production-oriented order baseline with durable idempotency, order-scoped resource reservations, transactional outbox delivery, fail-closed data scope, complete state transitions, and verified retry behavior.

**Architecture:** The create flow persists a CREATING order first, reserves inventory and coupon outside the order database transaction, and then atomically transitions to PENDING with an outbox event. Later commands update state, write an operation log, and insert outbox messages in one local transaction; inventory and coupon services consume those messages idempotently. Redis is only a concurrency accelerator; database uniqueness and resource state are the correctness source.

**Tech Stack:** Java 17, Spring Boot 3.2, Spring Cloud Alibaba, MyBatis-Plus, MySQL 8, Redis, RocketMQ through Spring Cloud Stream, JUnit 5, Mockito, Testcontainers, Docker Compose.

---

## Scope and execution order

The design covers several service boundaries. Execute the tasks in order; each task is testable on its own and should not be mixed with unrelated worktree changes.

1. Common contracts, unified web behavior, trace, data scope, idempotency, state machine, and message contracts.
2. Order schema, normalized entities, command DTOs, and mapper contracts.
3. Inventory reservations by order.
4. A concrete coupon-service.
5. Durable order creation orchestration.
6. Payment, cancel, timeout, delivery, completion, and refund commands.
7. Ordered transactional outbox and message consumers.
8. Compensation jobs, resilience, gateway scope, archive, and sharding adapters.
9. Integration tests, Docker smoke flow, and documentation.
10. Full reactor verification and requirement audit.

The plan intentionally does not include git staging or commits because no commit operation was requested.

When a targeted Maven command uses -am and the reactor contains modules without
the selected test class, append
-Dsurefire.failIfNoSpecifiedTests=false. This keeps the command focused without
turning an unrelated module's empty test selection into a false failure.

## File map

Common foundation:

- Modify: order-common/pom.xml
- Modify: order-common/src/main/java/com/alibaba/order/common/result/Result.java
- Create: order-common/src/main/java/com/alibaba/order/common/result/ErrorCode.java
- Modify: order-common/src/main/java/com/alibaba/order/common/exception/BusinessException.java
- Create: order-common/src/main/java/com/alibaba/order/common/exception/DependencyException.java
- Create: order-common/src/main/java/com/alibaba/order/common/exception/IdempotencyConflictException.java
- Create: order-common/src/main/java/com/alibaba/order/common/context/DataScopeProvider.java
- Modify: order-common/src/main/java/com/alibaba/order/common/context/DataPermissionContext.java
- Modify: order-common/src/main/java/com/alibaba/order/common/context/DataPermissionFilter.java
- Modify: order-common/src/main/java/com/alibaba/order/common/base/BaseService.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/OrderCommonWebAutoConfiguration.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/TraceIdFilter.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/DataPermissionMybatisConfig.java
- Create: order-common/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
- Create: order-common/src/main/java/com/alibaba/order/common/idempotent/IdempotencyStore.java
- Create: order-common/src/main/java/com/alibaba/order/common/idempotent/RedisIdempotencyStore.java
- Modify: order-common/src/main/java/com/alibaba/order/common/idempotent/IdempotentService.java
- Modify: order-common/src/main/java/com/alibaba/order/common/statemachine/OrderStateMachine.java
- Modify: order-common/src/main/java/com/alibaba/order/common/statemachine/OrderEvent.java
- Modify: order-common/src/main/java/com/alibaba/order/common/constant/OrderStatus.java
- Create: order-common/src/main/java/com/alibaba/order/common/message/MessageEnvelope.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessageType.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessageStatus.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessagePublisher.java

Order service:

- Modify: sql/init.sql
- Modify: order-service/src/main/java/com/alibaba/order/entity/Order.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/OrderItem.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/OrderLog.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/LocalMessage.java
- Create: order-service/src/main/java/com/alibaba/order/dto/CreateOrderItemRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/CreateOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/PayOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/RefundOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/OrderMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/OrderLogMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/LocalMessageMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/service/OrderService.java
- Modify: order-service/src/main/java/com/alibaba/order/service/impl/OrderServiceImpl.java
- Create: order-service/src/main/java/com/alibaba/order/service/impl/OrderCommandManager.java
- Create: order-service/src/main/java/com/alibaba/order/service/impl/OrderCreateOrchestrator.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/InventoryManager.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/CouponManager.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/LocalReliableMessageSender.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/StreamBridgeMessagePublisher.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/LoggingMessagePublisher.java
- Modify: order-service/src/main/java/com/alibaba/order/job/OrderCompensationJob.java
- Create: order-service/src/main/java/com/alibaba/order/job/OutboxDispatchJob.java
- Create: order-service/src/main/java/com/alibaba/order/job/StaleCreateJob.java
- Modify: order-service/src/main/java/com/alibaba/order/controller/OrderController.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/biz/OrderBizStrategy.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/biz/DefaultOrderBizStrategy.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/event/OrderDomainEvent.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/event/ReliableMessageOrderEventHandler.java

Inventory service:

- Modify: inventory-service/pom.xml
- Create: inventory-service/src/main/java/com/alibaba/inventory/entity/InventoryReservation.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/dto/InventoryReserveRequest.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/dto/ResourceCommandRequest.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/mapper/InventoryReservationMapper.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/mapper/InventoryMapper.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/service/InventoryService.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/service/impl/InventoryServiceImpl.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/controller/InventoryController.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/job/InventoryReservationExpiryJob.java

Coupon service:

- Modify: pom.xml
- Create: coupon-service/pom.xml
- Create: coupon-service/src/main/java/com/alibaba/coupon/CouponServiceApplication.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/entity/UserCoupon.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/entity/CouponLock.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/dto/CouponLockRequest.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/dto/CouponCommandRequest.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/mapper/UserCouponMapper.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/mapper/CouponLockMapper.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/service/CouponService.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/service/impl/CouponServiceImpl.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/controller/CouponController.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/job/CouponLockExpiryJob.java
- Create: coupon-service/src/main/resources/application.yml

Payment, gateway, docs, and tests:

- Modify: payment-service/src/main/java/com/alibaba/payment/manager/OrderManager.java
- Modify: payment-service/src/main/java/com/alibaba/payment/service/impl/PaymentServiceImpl.java
- Modify: payment-service/src/main/java/com/alibaba/payment/dto/PaymentCallbackRequest.java
- Modify: payment-service/src/main/java/com/alibaba/payment/manager/PaymentSignatureVerifier.java
- Modify: order-gateway/src/main/resources/application.yml
- Modify: order-gateway/src/main/resources/application-sentinel.yml
- Modify: order-service/src/main/resources/application.yml
- Modify: inventory-service/src/main/resources/application.yml
- Modify: payment-service/src/main/resources/application.yml
- Modify: docker-compose.yml
- Modify: README.md
- Create: scripts/smoke.ps1
- Create and modify tests under order-common/src/test, order-service/src/test, inventory-service/src/test, coupon-service/src/test, and payment-service/src/test as listed in each task.

---

### Task 1: Common contracts, unified web behavior, trace, and fail-closed scope

**Files:**
- Modify: order-common/pom.xml
- Create: order-common/src/main/java/com/alibaba/order/common/result/ErrorCode.java
- Create: order-common/src/main/java/com/alibaba/order/common/exception/DependencyException.java
- Create: order-common/src/main/java/com/alibaba/order/common/exception/IdempotencyConflictException.java
- Create: order-common/src/main/java/com/alibaba/order/common/context/DataScopeProvider.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/TraceIdFilter.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/OrderCommonWebAutoConfiguration.java
- Create: order-common/src/main/java/com/alibaba/order/common/config/DataPermissionMybatisConfig.java
- Create: order-common/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
- Modify: order-common/src/main/java/com/alibaba/order/common/result/Result.java
- Modify: order-common/src/main/java/com/alibaba/order/common/exception/BusinessException.java
- Modify: order-common/src/main/java/com/alibaba/order/common/context/DataPermissionContext.java
- Modify: order-common/src/main/java/com/alibaba/order/common/context/DataPermissionFilter.java
- Modify: order-common/src/main/java/com/alibaba/order/common/base/BaseService.java
- Test: order-common/src/test/java/com/alibaba/order/common/context/DataPermissionFilterTest.java
- Test: order-common/src/test/java/com/alibaba/order/common/result/OrderCommonWebAutoConfigurationTest.java
- Test: order-common/src/test/java/com/alibaba/order/common/context/DataPermissionContextTest.java

- [ ] **Step 1: Write failing tests**

Add tests proving missing tenant/user scope returns 401 for user endpoints; malformed scope values return 400; a caller cannot set ignoreDataPermission from a client header; ThreadLocal scope and MDC traceId are cleared in finally blocks; validation errors map to 400, business conflicts to 409, dependency failures to 503, and unknown exceptions to 500; and Result includes code, message, data, traceId, and timestamp.

Use these codes:

~~~java
public enum ErrorCode {
    SUCCESS(200, "success"),
    BAD_REQUEST(400, "bad request"),
    UNAUTHORIZED(401, "unauthorized"),
    FORBIDDEN(403, "forbidden"),
    NOT_FOUND(404, "not found"),
    CONFLICT(409, "conflict"),
    DEPENDENCY_UNAVAILABLE(503, "dependency unavailable"),
    SYSTEM_ERROR(500, "system error");
}
~~~

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-common -Dtest=DataPermissionFilterTest,OrderCommonWebAutoConfigurationTest test
~~~

Expected: compilation or assertion failure because the new provider, codes, and auto-configuration do not exist.

- [ ] **Step 3: Implement minimal common infrastructure**

Implement DataScopeProvider with a production extension point and a local header provider enabled only by property order.data-scope.mode=header. Missing scope must throw BusinessException with UNAUTHORIZED. Internal/system scope must be explicit and auditable.

Implement TraceIdFilter to accept a valid trace ID or generate a UUID, put it into MDC under traceId, write X-Trace-Id, and remove it in finally.

Register the shared exception advice and filters through Spring Boot auto-configuration so every service using order-common receives the same behavior.

Add the auto-configuration class name to
order-common/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports.

BaseService continues to expose get/list/count/page helpers, but permission enforcement is also applied by MyBatis tenant and data-permission interceptors so direct mapper calls cannot bypass tenant/user scope.

- [ ] **Step 4: Verify**

Run:

~~~powershell
mvn -pl order-common test
~~~

Expected: BUILD SUCCESS for order-common.

### Task 2: Durable idempotency accelerator, state machine, and message contracts

**Files:**
- Create: order-common/src/main/java/com/alibaba/order/common/idempotent/IdempotencyStore.java
- Create: order-common/src/main/java/com/alibaba/order/common/idempotent/RedisIdempotencyStore.java
- Create: order-common/src/main/java/com/alibaba/order/common/message/MessageEnvelope.java
- Modify: order-common/src/main/java/com/alibaba/order/common/idempotent/IdempotentService.java
- Modify: order-common/src/main/java/com/alibaba/order/common/constant/OrderStatus.java
- Modify: order-common/src/main/java/com/alibaba/order/common/statemachine/OrderEvent.java
- Modify: order-common/src/main/java/com/alibaba/order/common/statemachine/OrderStateMachine.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessageType.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessageStatus.java
- Modify: order-common/src/main/java/com/alibaba/order/common/message/MessagePublisher.java
- Test: order-common/src/test/java/com/alibaba/order/common/idempotent/IdempotentServiceTest.java
- Test: order-common/src/test/java/com/alibaba/order/common/statemachine/OrderStateMachineTest.java

- [ ] **Step 1: Write failing tests**

Idempotency tests must prove owner-token acquire, owner-only release, owner-only mark-success, cached result lookup, and different-owner release refusal. State-machine tests must cover every legal transition and several illegal transitions.

Use this store interface:

~~~java
public interface IdempotencyStore {
    Optional<Lease> tryAcquire(String key, Duration ttl);
    Optional<String> getResult(String key);
    void markSuccess(Lease lease, String result, Duration ttl);
    boolean release(Lease lease);

    record Lease(String key, String owner) {}
}
~~~

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-common -Dtest=IdempotentServiceTest,OrderStateMachineTest test
~~~

Expected: failures because the old Redis key deletes blindly, the state machine lacks CREATING/CREATE_FAILED/REFUND_FAIL transitions, and existing tests do not cover the complete transition matrix.

- [ ] **Step 3: Implement contracts**

Redis values use PROCESSING:<owner> and SUCCESS:<result>. Release and success write use compare-owner semantics so an expired worker cannot delete or overwrite a newer lease. Redis remains an optimization; later order tasks rely on database uniqueness as the durable truth.

Add statuses CREATING=-1, PENDING=0, PAID=1, SHIPPED=2, COMPLETED=3, REFUNDING=4, REFUNDED=5, CANCELLED=6, CLOSED=7, CREATE_FAILED=8.

Add events CREATE_SUCCESS, CREATE_FAIL, PAY_SUCCESS, DELIVER, COMPLETE, CANCEL, TIMEOUT_CLOSE, REFUND_APPLY, REFUND_SUCCESS, REFUND_FAIL.

MessageEnvelope contains messageId, messageType, businessKey, tenantId, aggregateVersion, traceId, occurredAt, and payload. MessagePublisher accepts MessageEnvelope and throws DependencyException when the transport rejects delivery.

- [ ] **Step 4: Verify**

Run:

~~~powershell
mvn -pl order-common test
~~~

Expected: BUILD SUCCESS for order-common.

### Task 3: Normalize order schema, entities, DTOs, and mapper contracts

**Files:**
- Modify: sql/init.sql
- Modify: order-service/src/main/java/com/alibaba/order/entity/Order.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/OrderItem.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/OrderLog.java
- Modify: order-service/src/main/java/com/alibaba/order/entity/LocalMessage.java
- Create: order-service/src/main/java/com/alibaba/order/dto/CreateOrderItemRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/CreateOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/PayOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/RefundOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/OrderMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/OrderLogMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/LocalMessageMapper.java
- Create: order-service/src/test/java/com/alibaba/order/dto/CreateOrderRequestTest.java

- [ ] **Step 1: Write failing DTO and schema-contract tests**

Tests must reject empty item lists, more than 100 items, non-positive quantity, negative sale price, blank requestId, missing payment amount, and non-positive refund amount. A valid two-item request must be accepted. A canonical request hash must stay stable for the same semantic request and change when item quantity or couponId changes.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-service -am -Dtest=CreateOrderRequestTest test
~~~

Expected: failures because the current DTO is single-product and userId is still supplied by the request body.

- [ ] **Step 3: Implement normalized order model**

Remove productId and quantity from t_order and Order. Add createRequestId, requestHash, couponId, discountAmount, paymentNo, closeReason, and version. Add userId to t_order_item and t_order_log. Add requestId and traceId to t_order_log. Add messageId, dedupKey, destination, aggregateVersion, traceId, sentTime, lockedBy, lockedUntil, and version to t_local_msg.

Add SQL constraints:

~~~sql
UNIQUE KEY uk_order_create_request (tenant_id, user_id, channel, create_request_id),
UNIQUE KEY uk_order_payment (tenant_id, payment_no),
UNIQUE KEY uk_order_log_request (tenant_id, order_no, event, request_id),
UNIQUE KEY uk_local_message_id (message_id),
UNIQUE KEY uk_local_message_dedup (dedup_key)
~~~

CreateOrderRequest contains requestId, channel, optional couponId, address, remark, and List<CreateOrderItemRequest> items. It does not contain userId. PayOrderRequest contains paymentNo, paymentAmount, and requestId. RefundOrderRequest contains refundNo, refundAmount, requestId, and reason.

- [ ] **Step 4: Implement mapper contracts**

OrderMapper exposes selectByCreateRequest, transition by expected status/version, selectStaleCreating, and selectTimeoutPending. OrderLogMapper exposes selectByRequest for duplicate operation detection. LocalMessageMapper exposes selectDue, claim, markSent, markFailed, and requeueDead signatures, with implementation completed in the outbox task.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl order-service -am -DskipTests compile
mvn -pl order-service -am -Dtest=CreateOrderRequestTest test
~~~

Expected: compilation succeeds and DTO tests pass.

### Task 4: Implement order-scoped inventory reservations

**Files:**
- Modify: sql/init.sql
- Modify: inventory-service/pom.xml
- Modify: inventory-service/src/main/java/com/alibaba/inventory/mapper/InventoryMapper.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/service/InventoryService.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/service/impl/InventoryServiceImpl.java
- Modify: inventory-service/src/main/java/com/alibaba/inventory/controller/InventoryController.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/entity/InventoryReservation.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/dto/InventoryReserveRequest.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/dto/ResourceCommandRequest.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/mapper/InventoryReservationMapper.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/job/InventoryReservationExpiryJob.java
- Modify: inventory-service/src/test/java/com/alibaba/inventory/service/InventoryServiceImplTest.java
- Create: inventory-service/src/test/java/com/alibaba/inventory/service/InventoryReservationConcurrencyTest.java

- [ ] **Step 1: Write failing reservation tests**

Cover reserve success, duplicate reserve without stock change, duplicate reserve with changed quantity rejected, confirm once, duplicate confirm, release once, duplicate release, restock after confirm, invalid state transitions, and expiry release.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl inventory-service -am -Dtest=InventoryServiceImplTest,InventoryReservationConcurrencyTest test
~~~

Expected: missing reservation types or assertion failures against the old productId/quantity-only API.

- [ ] **Step 3: Implement schema and service**

Add t_inventory_reservation with tenantId, orderNo, productId, quantity, requestHash, expireTime, state, version, and audit fields. Unique key is tenantId/orderNo/productId.

Reserve inserts the reservation and changes inventory with:

~~~sql
UPDATE t_inventory
SET available_stock = available_stock - #{quantity},
    locked_stock = locked_stock + #{quantity}
WHERE product_id = #{productId}
  AND available_stock >= #{quantity}
~~~

Confirm changes RESERVED to CONFIRMED and decrements locked stock. Release changes RESERVED to RELEASED and restores available stock. Restock changes CONFIRMED to RESTOCKED and restores available stock. Every update includes expected state and version. Cache writes happen after commit or through cache-aside reads.

- [ ] **Step 4: Implement JSON endpoints and expiry job**

Expose POST /api/inventory/reservations, /confirm, /release, and /restock with JSON bodies carrying tenantId, orderNo, requestId, and items. The expiry job releases only RESERVED rows past expiry and processes each row independently.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl inventory-service -am -Dtest=InventoryServiceImplTest,InventoryReservationConcurrencyTest test
~~~

Expected: all inventory tests pass.

### Task 5: Add the concrete coupon-service

**Files:**
- Modify: pom.xml
- Modify: sql/init.sql
- Create: coupon-service/pom.xml
- Create: coupon-service/src/main/java/com/alibaba/coupon/CouponServiceApplication.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/entity/UserCoupon.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/entity/CouponLock.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/dto/CouponLockRequest.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/dto/CouponCommandRequest.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/mapper/UserCouponMapper.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/mapper/CouponLockMapper.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/service/CouponService.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/service/impl/CouponServiceImpl.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/controller/CouponController.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/job/CouponLockExpiryJob.java
- Create: coupon-service/src/main/resources/application.yml
- Test: coupon-service/src/test/java/com/alibaba/coupon/service/CouponServiceImplTest.java

- [ ] **Step 1: Write failing coupon tests**

Cover lock success, duplicate lock, different order trying the same coupon, consume, release, duplicate consume/release, expired lock recovery, and no-coupon no-op behavior in the order-side manager.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl coupon-service -am -Dtest=CouponServiceImplTest test
~~~

Expected: module or class compilation failures.

- [ ] **Step 3: Implement coupon module**

Add t_user_coupon with AVAILABLE, LOCKED, USED, RELEASED, and EXPIRED states. Add t_coupon_lock unique by tenantId/couponId/orderNo. Lock requires matching tenant and user. Consume changes a same-order lock to USED. Release changes a same-order lock back to AVAILABLE. Duplicate commands in the target state return success; conflicting commands return CONFLICT.

- [ ] **Step 4: Implement endpoints and expiry**

Expose POST /api/coupon/lock, /consume, and /release with JSON bodies. Expiry job releases only LOCKED rows past expiry and processes each row in an independent transaction.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl coupon-service -am test
~~~

Expected: coupon-service and its dependencies pass.

### Task 6: Implement durable order creation orchestration

**Files:**
- Modify: order-service/src/main/java/com/alibaba/order/service/OrderService.java
- Modify: order-service/src/main/java/com/alibaba/order/service/impl/OrderServiceImpl.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/InventoryManager.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/CouponManager.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/biz/OrderBizStrategy.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/biz/DefaultOrderBizStrategy.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/event/OrderDomainEvent.java
- Modify: order-service/src/main/java/com/alibaba/order/extension/event/ReliableMessageOrderEventHandler.java
- Modify: order-service/src/main/java/com/alibaba/order/controller/OrderController.java
- Create: order-service/src/main/java/com/alibaba/order/service/impl/OrderCommandManager.java
- Create: order-service/src/main/java/com/alibaba/order/service/impl/OrderCreateOrchestrator.java
- Modify: order-service/src/test/java/com/alibaba/order/service/OrderServiceImplTest.java
- Create: order-service/src/test/java/com/alibaba/order/service/OrderCommandManagerTest.java

- [ ] **Step 1: Write failing orchestration tests**

Tests prove that create inserts one CREATING order/items/log, duplicate same-hash request returns the same order, duplicate different-hash request returns CONFLICT, InventoryManager and CouponManager are called outside OrderTx methods, success produces PENDING plus ORDER_CREATED outbox, coupon failure produces CREATE_FAILED plus inventory release command, and stale CREATING can resume.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-service -am -Dtest=OrderServiceImplTest,OrderCommandManagerTest test
~~~

Expected: failures because the current service performs remote calls and local writes in the same flow.

- [ ] **Step 3: Implement OrderCommandManager**

OrderCommandManager is a separate Spring bean from OrderCreateOrchestrator and
OrderServiceImpl so calls go through the OrderTx proxy rather than self-invocation.
It is the only class that changes order state. Its OrderTx methods are
startCreate, completeCreate, failCreate, and transition. startCreate uses the
unique create key and request hash. completeCreate uses CREATING to PENDING and
inserts a log plus ORDER_CREATED outbox row. failCreate uses CREATING to
CREATE_FAILED and inserts release outbox rows. transition uses the state machine,
expected status/version, operation-log idempotency, and outbox rows.

- [ ] **Step 4: Implement OrderCreateOrchestrator**

The orchestrator resolves tenant and user from DataPermissionContext, validates and hashes the request, calls startCreate, reserves inventory, locks optional coupon, then calls completeCreate. On remote failure it calls best-effort release outside a transaction and calls failCreate. A retry on CREATING resumes the same order rather than inserting another one.

- [ ] **Step 5: Update strategy and manager contracts**

OrderBizStrategy exposes supports, validate, calculateAmounts, and decorate. Default strategy calculates amounts from item price and quantity. InventoryManager and CouponManager send JSON bodies and validate both HTTP status and Result code. Selected coupon failure is fail-closed; missing coupon is no-op.

- [ ] **Step 6: Verify**

Run:

~~~powershell
mvn -pl order-service -am -Dtest=OrderServiceImplTest,OrderCommandManagerTest test
~~~

Expected: focused order creation tests pass.

### Task 7: Implement payment, cancel, timeout, delivery, completion, and refund commands

**Files:**
- Modify: order-service/src/main/java/com/alibaba/order/service/OrderService.java
- Modify: order-service/src/main/java/com/alibaba/order/service/impl/OrderServiceImpl.java
- Modify: order-service/src/main/java/com/alibaba/order/controller/OrderController.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/PayOrderRequest.java
- Modify: order-service/src/main/java/com/alibaba/order/dto/RefundOrderRequest.java
- Modify: payment-service/src/main/java/com/alibaba/payment/manager/OrderManager.java
- Modify: payment-service/src/main/java/com/alibaba/payment/service/impl/PaymentServiceImpl.java
- Modify: payment-service/src/main/java/com/alibaba/payment/dto/PaymentCallbackRequest.java
- Modify: payment-service/src/main/java/com/alibaba/payment/manager/PaymentSignatureVerifier.java
- Modify: order-service/src/test/java/com/alibaba/order/service/OrderServiceImplTest.java
- Modify: payment-service/src/test/java/com/alibaba/payment/service/PaymentServiceImplTest.java
- Create: payment-service/src/test/java/com/alibaba/payment/manager/OrderManagerTest.java

- [ ] **Step 1: Write failing command tests**

Cover pay amount mismatch, reused payment number, duplicate payment callback, pay versus timeout race, manual cancel, timeout close, deliver, complete, full refund apply, refund success, refund failure, and late payment after close. Payment manager tests must return Result code 409 and assert the callback is retried rather than marked successful.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-service,payment-service -am -Dtest=OrderServiceImplTest,PaymentServiceImplTest,OrderManagerTest test
~~~

Expected: failures for missing commands, missing amount validation, or ignored Result bodies.

- [ ] **Step 3: Implement commands through OrderCommandManager**

paySuccess validates paymentAmount equals payAmount, records paymentNo, and transitions PENDING to PAID. cancel and timeout only transition PENDING. deliver transitions PAID to SHIPPED. complete transitions SHIPPED to COMPLETED. refund apply accepts one full refund from PAID. refund success and failure operate from REFUNDING. Every command carries requestId and writes a log/outbox row in the local transaction.

If payment arrives after CLOSED, record PAYMENT_LATE_SUCCESS and return an accepted compensation result without changing CLOSED to PAID.

- [ ] **Step 4: Correct payment callback handling**

OrderManager deserializes Result<Void> and throws when body is null or code is not 200. PaymentServiceImpl marks its idempotency accelerator only after OrderManager returns success. PaymentSignatureVerifier rejects a blank secret outside the local development profile.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl order-service,payment-service -am -Dtest=OrderServiceImplTest,PaymentServiceImplTest,OrderManagerTest test
~~~

Expected: all selected tests pass.

### Task 8: Implement ordered transactional outbox and consumers

**Files:**
- Modify: order-service/src/main/java/com/alibaba/order/entity/LocalMessage.java
- Modify: order-service/src/main/java/com/alibaba/order/mapper/LocalMessageMapper.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/LocalReliableMessageSender.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/StreamBridgeMessagePublisher.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/LoggingMessagePublisher.java
- Create: order-service/src/main/java/com/alibaba/order/job/OutboxDispatchJob.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/message/InventoryMessageConsumer.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/message/CouponMessageConsumer.java
- Modify: inventory-service/pom.xml
- Modify: coupon-service/pom.xml
- Modify: order-service/src/test/java/com/alibaba/order/manager/LocalReliableMessageSenderTest.java
- Create: order-service/src/test/java/com/alibaba/order/job/OutboxDispatchJobTest.java

- [ ] **Step 1: Write failing outbox tests**

Tests prove envelope creation, transport false becomes FAILED, only one worker claims a message, abandoned SENDING becomes retryable, retry backoff reaches DEAD, and a later aggregateVersion cannot be claimed while an earlier version for the same order is unsent.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-service -am -Dtest=LocalReliableMessageSenderTest,OutboxDispatchJobTest test
~~~

Expected: failures because the current sender lacks claim state, envelope, ordering, and max retry.

- [ ] **Step 3: Implement mapper and worker**

selectDue returns INIT, FAILED, and expired SENDING rows whose earlier same-business-key versions are terminal. claim updates status to SENDING with lockedBy, lockedUntil, and version condition. markSent writes sentTime. markFailed increments retry count, schedules exponential backoff with jitter, and marks DEAD at the configured limit.

saveAndPublish inserts an outbox row inside the caller transaction and registers only an after-commit fast path. The scheduled worker is the correctness mechanism.

- [ ] **Step 4: Implement publisher and consumers**

StreamBridgeMessagePublisher sends MessageEnvelope, uses orderNo as partition key, and throws DependencyException when send returns false. Inventory and coupon consumers handle INVENTORY_CONFIRM, INVENTORY_RELEASE, INVENTORY_RESTOCK, COUPON_CONSUME, and COUPON_RELEASE idempotently.

LoggingMessagePublisher implements the same MessagePublisher contract and is
allowed only in local development. Add Spring Cloud Stream dependencies and
binding configuration to inventory-service and coupon-service before adding their
consumers.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl order-service,inventory-service,coupon-service -am test
~~~

Expected: selected modules pass.

### Task 9: Compensation, resilience, permissions, archive, and sharding

**Files:**
- Modify: order-service/src/main/java/com/alibaba/order/job/OrderCompensationJob.java
- Modify: order-service/src/main/java/com/alibaba/order/manager/OrderArchiveManager.java
- Modify: order-service/src/main/resources/application.yml
- Modify: order-service/src/main/resources/application-sentinel.yml
- Modify: order-service/src/main/resources/application-sharding.yml
- Modify: inventory-service/src/main/resources/application.yml
- Modify: coupon-service/src/main/resources/application.yml
- Modify: payment-service/src/main/resources/application.yml
- Modify: order-gateway/src/main/resources/application.yml
- Modify: order-gateway/src/main/resources/application-sentinel.yml
- Create: order-service/src/main/java/com/alibaba/order/job/StaleCreateJob.java
- Create: inventory-service/src/main/java/com/alibaba/inventory/job/InventoryReservationExpiryJob.java
- Create: coupon-service/src/main/java/com/alibaba/coupon/job/CouponLockExpiryJob.java
- Create: order-service/src/test/java/com/alibaba/order/job/OrderCompensationJobTest.java
- Create: inventory-service/src/test/java/com/alibaba/inventory/job/InventoryReservationExpiryJobTest.java
- Create: coupon-service/src/test/java/com/alibaba/coupon/job/CouponLockExpiryJobTest.java
- Create: order-common/src/test/java/com/alibaba/order/common/context/DataPermissionInterceptorTest.java
- Create: order-service/src/test/java/com/alibaba/order/manager/OrderArchiveManagerTest.java

- [ ] **Step 1: Write failing tests**

Cover one failed timeout candidate not rolling back the batch, stale CREATING resume/fail, expired inventory/coupon release once, dead outbox not retried automatically, missing scope rejection, cross-tenant rejection, internal system scope success, archive idempotency, and logical table names under sharding profile.

- [ ] **Step 2: Verify tests fail first**

Run:

~~~powershell
mvn -pl order-common,order-service,inventory-service,coupon-service -am -Dtest=OrderCompensationJobTest,InventoryReservationExpiryJobTest,CouponLockExpiryJobTest,DataPermissionInterceptorTest,OrderArchiveManagerTest test
~~~

Expected: missing classes or old behavior failures.

- [ ] **Step 3: Implement jobs and resilience**

Jobs select IDs and process each candidate in an independent transaction. No job calls an external service while holding a local transaction. Managers use bounded connect/read timeouts. Command fallbacks never report false success. Sentinel resources are named for create, payment callback, cancel, and outbox dispatch. Local Sentinel remains disabled; production configuration requires real rules.

- [ ] **Step 4: Implement permission and archive behavior**

MyBatis tenant and data-permission interceptors apply tenant and owner predicates to user-owned tables. Internal jobs enter an explicit system scope. Gateway strips incoming user scope headers and forwards only trusted local-development or authenticated scope. Archive manager copies the complete order aggregate, including item/log snapshots, and is idempotent by source order number.

- [ ] **Step 5: Verify**

Run:

~~~powershell
mvn -pl order-common,order-service,inventory-service,coupon-service,order-gateway -am test
~~~

Expected: selected modules pass.

### Task 10: Integration tests, smoke script, documentation, and final audit

**Files:**
- Modify: pom.xml
- Modify: order-service/pom.xml
- Modify: inventory-service/pom.xml
- Modify: coupon-service/pom.xml
- Modify: payment-service/pom.xml
- Modify: docker-compose.yml
- Modify: conf/application.properties
- Modify: README.md
- Create: order-service/src/test/java/com/alibaba/order/integration/OrderBaselineIntegrationTest.java
- Create: order-service/src/test/resources/application-test.yml
- Create: scripts/smoke.ps1
- Create: docs/superpowers/plans/2026-07-23-order-baseline-verification.md

- [ ] **Step 1: Write failing integration tests**

Use MySQL 8 and Redis Testcontainers. Cover twenty concurrent identical creates, changed-payload duplicate conflict, concurrent payment versus timeout, duplicate payment/cancel/refund commands, two outbox workers, abandoned SENDING retry, stale CREATING recovery, and missing/cross-tenant scope rejection.

- [ ] **Step 2: Verify integration tests fail first**

Run:

~~~powershell
mvn -pl order-service -am -Pintegration -Dtest=OrderBaselineIntegrationTest test
~~~

Expected: the profile or assertions fail until schema, containers, and behavior are complete.

- [ ] **Step 3: Implement integration profile and smoke script**

Add the Testcontainers version to root dependency management and add MySQL,
Redis, and JUnit 5 Testcontainers dependencies to the service test classpaths.
DynamicPropertySource injects MySQL and Redis container URLs. Disable Nacos,
Sentinel, and real RocketMQ in integration tests and use a deterministic
accepted-message recorder. The smoke script starts local infrastructure,
initializes schemas, starts order, inventory, coupon, payment, and gateway
services, then verifies create, payment, cancel, timeout, and refund flows by API
and database state.

- [ ] **Step 4: Update Docker Compose and README**

Compose must initialize the Nacos database, put dependent containers on the same network, configure RocketMQ broker advertisement for host clients, add coupon-service, and expose documented ports. README must document modules, startup commands, required local headers, JSON examples, message retry/dead operations, test profiles, and local versus production transport behavior.

- [ ] **Step 5: Run final verification**

Run:

~~~powershell
mvn -pl order-common,inventory-service,coupon-service,order-service,payment-service -am test
mvn -pl order-service -am -Pintegration test
mvn test
powershell -ExecutionPolicy Bypass -File .\scripts\smoke.ps1
~~~

If the configured Maven repository is not writable, rerun tests with a workspace-local repository without changing project code:

~~~powershell
mvn -Dmaven.repo.local="$PWD\.m2\repository" test
~~~

Expected: every command that is run completes with BUILD SUCCESS or exit code 0. Record environment-only failures separately and do not claim completion for tests that did not execute.

- [ ] **Step 6: Requirement audit**

Create the verification note mapping each objective item to evidence: schema/entities, state-machine-only updates, idempotency, outbox retry/dead-letter, unified web behavior, data permission, BaseService paging, extension points, resource consistency, Sentinel/degrade/rate-limit configuration, archive/sharding, Docker smoke flow, and full Maven output.

## Self-review

This plan covers the approved design sections: common base, normalized order model, inventory reservation, coupon-service, saga creation, state commands, outbox, compensation, permission, archive/sharding, tests, smoke flow, and audit. It contains no unresolved planning gap or unspecified implementation step. Types introduced in early tasks are reused by later tasks with the same names. The execution path is TDD-first and keeps remote calls outside order state-change transactions.

## Execution choice

Plan implementation must now use one of these modes:

1. Subagent-Driven (recommended): dispatch a fresh subagent per task and review between tasks.
2. Inline Execution: execute tasks in this session using executing-plans with checkpoints.
