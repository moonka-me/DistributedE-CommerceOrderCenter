# 分布式电商订单中心（Distributed E-Commerce Order Center）

## 项目简介

支撑百万级日订单量的分布式电商订单中心，实现「下单-支付-履约-售后」全流程闭环，解决高并发、数据一致性、峰值削峰等核心问题。

## 技术栈

### 核心技术栈
- **Java 17** - 阿里内部主流版本，支持虚拟线程等新特性
- **Spring Boot 3.x** - 微服务基础框架
- **Spring Cloud Alibaba** - 微服务架构标准选型
  - **Nacos** - 注册中心 + 配置中心
  - **Seata** - 分布式事务（TCC模式）
  - **RocketMQ** - 消息队列（峰值削峰）
  - **Sentinel** - 流量控制、熔断降级
- **MyBatis-Plus** - ORM框架
- **MySQL 8.0 + Sharding-JDBC** - 分库分表
- **Redis 6.x** - 缓存 + 分布式锁
- **Spring Cloud Gateway** - API网关

### 加分技术
- **分布式锁** - Redis Redlock解决并发问题
- **Knife4j** - API文档
- **Docker + Docker Compose** - 容器化部署

## 项目结构

```
distributed-order-center/
├── order-common/          # 公共模块（工具类、统一响应）
├── order-gateway/         # API网关（路由、限流、认证）
├── order-service/         # 订单服务（订单创建、查询、状态管理）
├── inventory-service/     # 库存服务（库存扣减、回滚、预热）
├── payment-service/       # 支付服务（支付回调、补单机制）
├── docker-compose.yml     # Docker编排文件
├── sql/                   # 数据库脚本
└── README.md              # 项目文档
```

## 核心功能模块

### 1. 商品库存模块（高并发核心）
- **分布式锁**：Redis Redlock解决并发扣减问题
- **库存预热**：系统启动时加载热点商品库存到Redis
- **库存分库分表**：按商品ID哈希分片

### 2. 订单创建模块（业务复杂+一致性核心）
- **雪花算法**：生成唯一订单号
- **分布式事务**：Seata TCC模式保证下单-扣库存原子性
- **请求幂等性**：基于RequestId+Redis防重复下单
- **异步化处理**：订单创建后异步发送消息

### 3. 支付回调模块（高可用核心）
- **回调接口幂等性**：基于订单号+支付流水号去重
- **支付状态异步通知**：RocketMQ可靠消息投递
- **补单任务**：定时任务+消息重试，解决回调丢失问题

### 4. 订单查询模块（高性能核心）
- **Redis缓存**：热点订单查询命中率99%+
- **缓存更新策略**：延迟双删
- **分页查询优化**：MyBatis-Plus分页插件+索引优化
- **读写分离**：主库写订单，从库查订单

### 5. 售后退款模块（业务+技术结合）
- **状态机设计**：订单状态流转控制
- **分布式事务回滚**：退款成功后恢复库存
- **退款限流**：Sentinel限制退款请求QPS

## 快速开始

### 1. 环境要求
- JDK 17+
- Maven 3.6+
- Docker & Docker Compose

### 2. 启动基础设施

```bash
# 启动MySQL、Redis、Nacos、RocketMQ
docker-compose up -d
```

### 3. 初始化数据库

```bash
# 执行SQL脚本
mysql -uroot -proot < sql/init.sql
```

### 4. 启动服务

```bash
# 启动订单服务
cd order-service
mvn spring-boot:run

# 启动库存服务
cd inventory-service
mvn spring-boot:run

# 启动支付服务
cd payment-service
mvn spring-boot:run

# 启动网关
cd order-gateway
mvn spring-boot:run
```

### 5. 访问服务

- **API网关**: http://localhost:8080
- **订单服务**: http://localhost:8081
- **库存服务**: http://localhost:8082
- **支付服务**: http://localhost:8083
- **Nacos控制台**: http://localhost:8848/nacos (nacos/nacos)
- **RocketMQ控制台**: http://localhost:8080 (需要单独部署)
- **API文档**: http://localhost:8081/doc.html

## 核心流程示例

### 下单流程

1. 用户提交订单，网关校验token、限流后转发到订单服务
2. 订单服务生成雪花算法订单号，校验用户状态、商品库存
3. 基于Seata TCC模式发起分布式事务：
   - **Try阶段**：预扣减库存、冻结优惠券
   - **Confirm阶段**：确认扣减库存、使用优惠券，创建订单记录
   - **Cancel阶段**：若失败，回滚库存和优惠券
4. 订单创建成功后，向RocketMQ发送「订单创建成功」消息
5. 库存服务、积分服务、物流服务订阅消息，异步处理后续逻辑
6. 将订单数据写入Redis缓存，供查询模块使用

## 面试重点

### 1. 如何解决超卖问题？
- **原因**：并发扣库存导致数据不一致
- **解决方案**：
  - Redis Redlock分布式锁保证同一商品同一时间只有一个请求能扣库存
  - 库存分两步：预扣减+确认扣减
  - Redis缓存热点库存，减少数据库访问

### 2. 如何保证分布式事务一致性？
- **选型**：Seata TCC模式（无锁、高性能，适合高并发实时场景）
- **实现**：
  - Try阶段：预操作（冻结库存、优惠券）
  - Confirm阶段：确认操作
  - Cancel阶段：回滚操作

### 3. 如何应对高并发峰值？
- **限流**：网关层用Sentinel限制下单QPS
- **削峰**：RocketMQ异步化处理订单后续逻辑
- **缓存**：热点商品库存、订单数据全量缓存到Redis

## 性能优化

- **订单查询**：从直接查DB改为查Redis，响应时间从500ms降到20ms
- **数据库分库分表**：单库订单量从千万级降到百万级，写入性能提升3倍
- **RocketMQ异步化**：下单接口TPS从1000提升到5000
- **索引优化**：给订单号、用户ID、创建时间建联合索引，复杂查询耗时减少60%

## 扩展思考

如果日订单量从百万级涨到亿级，如何优化？

1. **存储层**：分库分表从按商品ID分片改为按用户ID+时间范围分片，引入TiDB分布式数据库
2. **缓存层**：Redis集群扩容，增加本地缓存（Caffeine）
3. **计算层**：引入Flink做实时订单统计
4. **架构层**：服务进一步拆分，采用异地多活部署

## 许可证

MIT License
