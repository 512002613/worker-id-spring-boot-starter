# worker-id-starter

一个 Spring Boot Starter，**自动从主流服务注册/发现中心获取并维护当前服务的“机器号(worker id)”**，并通过一个**静态方法**对外暴露：

```java
int machineNumber = WorkerId.current();   // 即机器号
```

雪花算法、Leaf、UidGenerator 等“需要全局唯一机器号”的分布式 ID 方案**只是它的使用场景之一**——本 Starter 本身只负责一件事：把“**申请机器号 + 续约保活 + 释放回收**”下沉到你已经有的服务发现中心去完成，让你在任何代码位置都能拿到一个集群内全局唯一的机器号，而不用手工配置分配表。

> 适用痛点：分布式集群里每个实例必须拿到全局唯一的机器号（默认最多 1024 个）。用配置文件写死、数据库自增、启动参数传，在弹性扩缩容、滚动发布、容器漂移时都很麻烦。

---

## 1. 它做什么

启动时按 `worker.id.type` 从对应注册中心**申请一个全局唯一的机器号**，并注入静态门面 `WorkerId`；后台 `WorkerIdRenewScheduler` 定时调用 `renew()` 做**续约/保活/崩溃重申请**（即“维护更新”）；优雅下线时 `release()` 自动释放占用。

> **启动弹性（fail-soft）**：若注册中心在应用启动时尚不可达，不会拖垮整个应用启动——分配会推迟到后台调度器重试，`WorkerId.current()` 在分配成功前抛出 `IllegalStateException`，待注册中心恢复后自动补齐。

对外唯一需要关心的方法就是静态方法 `WorkerId.current()`（别名 `WorkerId.machineId()`），不需要依赖注入：

```java
@RestController
public class IdController {
    @GetMapping("/worker-id")
    public int workerId() {
        return WorkerId.current();   // 机器号，集群内全局唯一
    }
}
```

---

## 2. 架构

```
              ┌──────────────────────────────┐
              │   WorkerId (静态门面)          │  WorkerId.current()  ← 你直接调用
              └──────────────┬───────────────┘
                             │ 由 Holder 同步
                     ┌───────▼────────┐
                     │  WorkerIdHolder │  持有当前 workerId，变更时发事件
                     └───────┬────────┘
                             │ allocate() / renew() / release()
              ┌──────────────▼───────────────┐
              │   WorkerIdAllocator (接口)     │
              │   具体实现由 Provider 注入       │
              └──────────────┬───────────────┘
     ┌───────────┬──────────┼──────────┬──────────┬──────────┬──────────┐
   Local       Redis     Zookeeper   Consul      Nacos       Etcd
   (core)     (模块)      (模块)      (模块)       (模块)      (模块)
```

- **core 只依赖 Spring Boot + Jackson**，不包含任何注册中心客户端。
- 每个注册中心是一个**独立可选模块**，按需引入；只引入你用的那个，就不会拉进其它客户端的重依赖。
- 启动时 `WorkerIdAutoConfiguration` 收集所有 `WorkerIdAllocatorProvider`，按 `worker.id.type` 选择其一，构建 `WorkerIdAllocator` → `WorkerIdHolder`（同步到 `WorkerId`）。

---

## 3. 快速开始

### 3.1 引入依赖

引入核心，再**按需**引入对应注册中心模块（只选一个即可）：

```xml
<!-- 核心（必选，仅 Spring Boot 依赖） -->
<dependency>
    <groupId>com.liu</groupId>
    <artifactId>worker-id-core</artifactId>
    <version>1.0.0</version>
</dependency>

<!-- 选一个后端，例如 Consul（其余同理；不引则不拉对应客户端依赖） -->
<dependency>
    <groupId>com.liu</groupId>
    <artifactId>worker-id-consul</artifactId>
    <version>1.0.0</version>
</dependency>
```

> 依赖明细（core 不含任何注册中心客户端，模块间互不依赖）：
> | 模块 | 关键依赖 |
> | --- | --- |
> | `worker-id-core` | spring-boot |
> | `worker-id-redis` | spring-boot-starter-data-redis |
> | `worker-id-zookeeper` | curator-recipes 5.5 |
> | `worker-id-consul` | consul-api 1.4.5（兼容 Consul 1.4.x） |
> | `worker-id-nacos` | nacos-client 2.2.3 |
> | `worker-id-etcd` | jetcd-core 0.7.7 |

### 3.2 配置

```yaml
worker:
  id:
    type: consul                 # LOCAL | REDIS | ZOOKEEPER | CONSUL | NACOS | ETCD
    instance-id: ${HOSTNAME}     # 建议用 pod/主机名，重启可复用同一机器号
    renew-enabled: true          # 后台续约定时任务
    renew-interval-ms: 10000
    consul:
      host: 127.0.0.1
      port: 8500
      base-path: workerid/workers
      session-ttl-seconds: 30
```

### 3.3 使用

```java
import com.liu.workerid.core.WorkerId;

// 任意位置，无需注入
int machineNumber = WorkerId.current();      // 机器号
int same = WorkerId.machineId();             // 别名
String who = WorkerId.instanceId();          // 当前实例标识
boolean ok = WorkerId.allocated();           // 是否已分配
```

查看实例标识/分配状态亦可注入 `WorkerIdHolder`；机器号在续约中因崩溃重申请而变更时，会发布 Spring 的 `WorkerIdChangedEvent`（可直接用 `@EventListener(WorkerIdChangedEvent.class)` 监听），同时核心会自动收集容器中所有 `WorkerIdChangeListener` bean 并回调。

---

## 4. 各后端配置

| type | 借助的协调原语 | 重启后是否稳定复用 | 备注 |
| --- | --- | --- | --- |
| `LOCAL` | 无 | ✅ | 固定值，适合静态/单节点 |
| `REDIS` | Redis `SET NX` + TTL | ✅（instance-id 稳定时） | 任意注册中心（含 Eureka）都能用 |
| `ZOOKEEPER` | 临时顺序节点 | ❌ | ephemeral 随会话释放 |
| `CONSUL` | KV + CAS | ✅ | 使用 `consul-api` 1.4.5（兼容 Consul 1.4.x） |
| `NACOS` | 配置 CAS（md5） | ✅ | 配置项级乐观锁 |
| `ETCD` | Lease 租约 | ❌ | 租约过期自动回收 |

### LOCAL（默认，零依赖）
```yaml
worker.id.type: local
worker.id.local.worker-id: 1
```

### REDIS（适合 Eureka 等无协调原语的注册中心）
```yaml
worker.id.type: redis
worker.id.redis.key-prefix: workerid:workers
worker.id.redis.ttl-seconds: 30
```
需引入 `worker-id-redis`（含 `spring-boot-starter-data-redis`）并提供 `StringRedisTemplate`。

### ZOOKEEPER
```yaml
worker.id.type: zookeeper
worker.id.zookeeper.connect-string: 127.0.0.1:2181
worker.id.zookeeper.base-path: /workerid/workers
worker.id.zookeeper.session-timeout-ms: 60000
```

### CONSUL（兼容 1.4.x，使用 consul-api 1.4.5）
```yaml
worker.id.type: consul
worker.id.consul.host: 127.0.0.1
worker.id.consul.port: 8500
worker.id.consul.base-path: workerid/workers
worker.id.consul.session-ttl-seconds: 30
# worker.id.consul.acl-token: xxxx   # 如需 ACL
```

### NACOS
```yaml
worker.id.type: nacos
worker.id.nacos.server-addr: 127.0.0.1:8848
worker.id.nacos.namespace: ""
worker.id.nacos.group: WORKERID
worker.id.nacos.data-id: workerid-allocations
worker.id.nacos.ttl-seconds: 30
```

### ETCD
```yaml
worker.id.type: etcd
worker.id.etcd.endpoints: http://127.0.0.1:2379
worker.id.etcd.base-path: /workerid/workers
worker.id.etcd.lease-ttl-seconds: 30
```

---

## 5. 高级

### 机器号位数
`worker.id.worker-id-bits`（默认 10，最多 1023 个实例）可调；约束：`workerIdBits ∈ (0, 20]`。

### 自定义分配器（接入自有存储）
实现 `WorkerIdAllocator`，再提供一个 `WorkerIdAllocatorProvider` 的 `@Bean`，其 `type()` 返回一个**自定义字符串**（例如 `my-store`），并把 `worker.id.type` 设为同一个字符串，核心会自动装配选中（`type` 为字符串匹配，大小写不敏感，故可无限扩展后端）。

### 优雅下线
`WorkerIdAllocator` 在核心自动配置中以 `destroyMethod="release"` 注册，Spring 关闭时会真正调用 `release()` 清理注册中心占用（Consul/Nacos/Redis/Etcd 显式删除键/撤销租约；Zookeeper 为临时节点，断会话自动失效）。与此同时，`WorkerIdHolder` 以 `destroyMethod="close"` 解绑静态门面 `WorkerId`，避免关闭后 `WorkerId.current()` 仍返回旧号。

### 关于 `@EnableWorkerId`
核心 `WorkerIdAutoConfiguration` 已通过 `META-INF/spring.factories` 注册为自动配置，无需显式注解即可生效；`@EnableWorkerId` 仅用于“关闭了全量 auto-config”的场景。注意：各后端模块（consul/redis/nacos/zookeeper/etcd）的 provider 也是经由**各自的** `spring.factories` 自动配置注册的——一旦全局关闭 auto-config，这些 provider 不会加载，此时只有 `type=local` 可用，非 local 的 `worker.id.type` 会因找不到 provider 而报错。非 local 后端必须保持 auto-config 开启（或显式开启对应后端自动配置）。

---

## 6. 构建 / 安装到本地仓库

```bash
mvn clean install
```

会构建：`worker-id-core` + `worker-id-{redis,zookeeper,consul,nacos,etcd}` + `worker-id-sample`。

样例应用（默认 local 模式，无需任何外部服务即可运行）：
```bash
cd worker-id-sample
mvn spring-boot:run
curl http://localhost:8080/worker-id
# {"workerId":1,"machineId":1,"instanceId":"...","allocated":true}
```
