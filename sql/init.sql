CREATE DATABASE IF NOT EXISTS order_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE order_db;

CREATE TABLE IF NOT EXISTS t_order (
    order_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tenant id',
    order_no VARCHAR(64) NOT NULL UNIQUE COMMENT 'order number',
    user_id BIGINT NOT NULL COMMENT 'user id',
    channel VARCHAR(32) NOT NULL DEFAULT 'DEFAULT' COMMENT 'order channel',
    create_request_id VARCHAR(64) NOT NULL COMMENT 'client create request id',
    request_hash CHAR(64) NOT NULL COMMENT 'canonical create request hash',
    coupon_id BIGINT COMMENT 'selected coupon id',
    total_amount DECIMAL(10,2) NOT NULL COMMENT 'total amount',
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'discount amount',
    pay_amount DECIMAL(10,2) NOT NULL COMMENT 'pay amount',
    status INT NOT NULL DEFAULT -1 COMMENT 'order status',
    payment_no VARCHAR(64) COMMENT 'payment number',
    address VARCHAR(255) COMMENT 'receiver address',
    remark VARCHAR(500) COMMENT 'remark',
    pay_expire_time DATETIME COMMENT 'payment expire time',
    close_reason VARCHAR(255) COMMENT 'close reason',
    version INT NOT NULL DEFAULT 0 COMMENT 'optimistic lock version',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT 'logic delete flag',
    UNIQUE KEY uk_order_create_request (tenant_id, user_id, channel, create_request_id),
    UNIQUE KEY uk_order_payment (tenant_id, payment_no),
    INDEX idx_tenant_user (tenant_id, user_id),
    INDEX idx_order_no (order_no),
    INDEX idx_status_expire (status, pay_expire_time),
    INDEX idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='order master table';

CREATE TABLE IF NOT EXISTS t_order_item (
    item_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tenant id',
    order_id BIGINT NOT NULL COMMENT 'order id',
    order_no VARCHAR(64) NOT NULL COMMENT 'order number',
    user_id BIGINT NOT NULL COMMENT 'user id',
    product_id BIGINT NOT NULL COMMENT 'product id',
    product_name VARCHAR(128) COMMENT 'product name',
    quantity INT NOT NULL COMMENT 'quantity',
    sale_price DECIMAL(10,2) NOT NULL COMMENT 'sale price',
    pay_amount DECIMAL(10,2) NOT NULL COMMENT 'pay amount',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    INDEX idx_order_no (order_no),
    INDEX idx_product_id (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='order item table';

CREATE TABLE IF NOT EXISTS t_order_log (
    log_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tenant id',
    order_no VARCHAR(64) NOT NULL COMMENT 'order number',
    user_id BIGINT NOT NULL COMMENT 'user id',
    request_id VARCHAR(64) NOT NULL COMMENT 'command request id',
    from_status INT COMMENT 'from status',
    to_status INT NOT NULL COMMENT 'to status',
    event VARCHAR(64) NOT NULL COMMENT 'status event',
    operator_type VARCHAR(32) NOT NULL COMMENT 'operator type',
    operator_id VARCHAR(64) COMMENT 'operator id',
    remark VARCHAR(500) COMMENT 'remark',
    trace_id VARCHAR(128) COMMENT 'trace id',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_order_log_request (tenant_id, order_no, event, request_id),
    INDEX idx_order_no (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='order operation log table';

CREATE TABLE IF NOT EXISTS t_local_msg (
    msg_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tenant id',
    message_id VARCHAR(64) NOT NULL COMMENT 'stable message id',
    dedup_key VARCHAR(192) NOT NULL COMMENT 'deduplication key',
    destination VARCHAR(128) NOT NULL COMMENT 'broker destination',
    msg_type VARCHAR(64) NOT NULL COMMENT 'message type',
    business_key VARCHAR(128) NOT NULL COMMENT 'business key',
    aggregate_version BIGINT NOT NULL DEFAULT 0 COMMENT 'aggregate version',
    trace_id VARCHAR(128) COMMENT 'trace id',
    payload TEXT NOT NULL COMMENT 'message payload',
    status INT NOT NULL DEFAULT 0 COMMENT '0-init, 1-sent, 2-failed, 3-sending, 4-dead',
    retry_count INT NOT NULL DEFAULT 0 COMMENT 'retry count',
    next_retry_time DATETIME NOT NULL COMMENT 'next retry time',
    last_error VARCHAR(1000) COMMENT 'last error',
    sent_time DATETIME COMMENT 'successful send time',
    locked_by VARCHAR(128) COMMENT 'dispatch worker id',
    locked_until DATETIME COMMENT 'dispatch lease expiry',
    version INT NOT NULL DEFAULT 0 COMMENT 'optimistic lock version',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_local_message_id (message_id),
    UNIQUE KEY uk_local_message_dedup (dedup_key),
    INDEX idx_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='local reliable message table';

CREATE TABLE IF NOT EXISTS t_order_archive (
    archive_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tenant id',
    order_id BIGINT NOT NULL COMMENT 'source order id',
    order_no VARCHAR(64) NOT NULL COMMENT 'order number',
    user_id BIGINT NOT NULL COMMENT 'user id',
    channel VARCHAR(32) NOT NULL COMMENT 'order channel',
    pay_amount DECIMAL(10,2) NOT NULL COMMENT 'pay amount',
    status INT NOT NULL COMMENT 'order status',
    order_create_time DATETIME COMMENT 'source order create time',
    archived_time DATETIME NOT NULL COMMENT 'archive time',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_archive_order_no (order_no),
    INDEX idx_archive_tenant_user (tenant_id, user_id),
    INDEX idx_archive_time (archived_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='history order archive table';

-- Sharding extension note:
-- For large data volumes, keep the logical table names above and map t_order,
-- t_order_item and t_order_log to physical tables such as t_order_0..t_order_15
-- in ShardingSphere configuration. Business code should keep using logical names.

CREATE DATABASE IF NOT EXISTS inventory_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE inventory_db;

CREATE TABLE IF NOT EXISTS t_inventory (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL UNIQUE COMMENT 'product id',
    total_stock INT NOT NULL DEFAULT 0 COMMENT 'total stock',
    available_stock INT NOT NULL DEFAULT 0 COMMENT 'available stock',
    locked_stock INT NOT NULL DEFAULT 0 COMMENT 'locked stock',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_product_id (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='inventory table';

CREATE TABLE IF NOT EXISTS t_inventory_reservation (
    reservation_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL COMMENT 'tenant id',
    order_no VARCHAR(64) NOT NULL COMMENT 'order number',
    product_id BIGINT NOT NULL COMMENT 'product id',
    quantity INT NOT NULL COMMENT 'reserved quantity',
    request_id VARCHAR(64) NOT NULL COMMENT 'reserve request id',
    request_hash CHAR(64) NOT NULL COMMENT 'canonical reservation payload hash',
    expire_time DATETIME NOT NULL COMMENT 'reservation expiry time',
    state VARCHAR(16) NOT NULL COMMENT 'reservation state',
    version INT NOT NULL DEFAULT 0 COMMENT 'optimistic lock version',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT 'logic delete flag',
    UNIQUE KEY uk_inventory_reservation_order_product (tenant_id, order_no, product_id),
    INDEX idx_inventory_reservation_expire (state, expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='order-scoped inventory reservation';

INSERT INTO t_inventory (product_id, total_stock, available_stock, locked_stock) VALUES
(1001, 1000, 1000, 0),
(1002, 2000, 2000, 0),
(1003, 500, 500, 0)
ON DUPLICATE KEY UPDATE total_stock=VALUES(total_stock), available_stock=VALUES(available_stock);

CREATE DATABASE IF NOT EXISTS coupon_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE coupon_db;

CREATE TABLE IF NOT EXISTS t_user_coupon (
    user_coupon_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL COMMENT 'tenant id',
    coupon_id BIGINT NOT NULL COMMENT 'coupon id',
    user_id BIGINT NOT NULL COMMENT 'owner user id',
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'discount amount',
    minimum_spend DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'minimum spend',
    valid_from DATETIME COMMENT 'validity start',
    valid_until DATETIME COMMENT 'validity end',
    state VARCHAR(16) NOT NULL COMMENT 'coupon state',
    version INT NOT NULL DEFAULT 0 COMMENT 'optimistic lock version',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT 'logic delete flag',
    UNIQUE KEY uk_user_coupon_owner (tenant_id, user_id, coupon_id),
    INDEX idx_user_coupon_state (tenant_id, user_id, state)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='user-owned coupon';

CREATE TABLE IF NOT EXISTS t_coupon_lock (
    lock_id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL COMMENT 'tenant id',
    coupon_id BIGINT NOT NULL COMMENT 'coupon id',
    user_id BIGINT NOT NULL COMMENT 'owner user id',
    order_no VARCHAR(64) NOT NULL COMMENT 'order number',
    request_id VARCHAR(64) NOT NULL COMMENT 'lock request id',
    request_hash CHAR(64) NOT NULL COMMENT 'canonical lock payload hash',
    expire_time DATETIME NOT NULL COMMENT 'lock expiry time',
    state VARCHAR(16) NOT NULL COMMENT 'lock state',
    version INT NOT NULL DEFAULT 0 COMMENT 'optimistic lock version',
    create_user_id BIGINT COMMENT 'created by',
    update_user_id BIGINT COMMENT 'updated by',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT 'logic delete flag',
    UNIQUE KEY uk_coupon_lock_order (tenant_id, coupon_id, order_no),
    INDEX idx_coupon_lock_expire (state, expire_time),
    INDEX idx_coupon_lock_owner (tenant_id, user_id, coupon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='order-scoped coupon lock';
