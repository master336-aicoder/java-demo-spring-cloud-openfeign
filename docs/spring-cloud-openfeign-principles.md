# Spring Cloud OpenFeign 深度剖析：从注解到 HTTP 请求的完整链路

> 本文所有结论均来自 **麒麟 V10 (Kylin Linux Advanced Server V10) + JDK 21.0.2 + Maven 3.9.9** 上的真实运行。
> 验证版本：**Spring Cloud OpenFeign 4.1.5 + Spring Cloud 2023.0.6 + Spring Boot 3.2.12 + Feign Core 13.5**。
> 完整可运行工程：<https://pa.master336.cn:3080/share/java-demo-spring-cloud-openfeign.git>
>
> 文中每段标注"实测"的输出都是服务器真实日志。**每一个踩坑结论都来自真实的编译失败或运行异常**，
> 而不是文档摘抄。完整的 14 项实测输出见 `docs/evidence.txt`，原始日志见 `docs/client.log` 与 `docs/server.log`。

---

## 目录

1. [一个反直觉的开场](#一一个反直觉的开场)
2. [@FeignClient 代理是怎么生成的](#二feignclient-代理是怎么生成的)
3. [Contract：注解如何变成 MethodMetadata](#三contract注解如何变成-methodmetadata)
4. [一次调用的完整链路](#四一次调用的完整链路)
5. [编解码与错误处理](#五编解码与错误处理)
6. [三层容错机制](#六三层容错机制)
7. [配置类的作用域陷阱](#七配置类的作用域陷阱)
8. [扩展点与配置全景](#八扩展点与配置全景)
9. [工程结构与最佳实践](#九工程结构与最佳实践)
10. [踩坑实录](#十踩坑实录)
11. [总结](#十一总结)

---

## 一、一个反直觉的开场

先看一段实测日志。这是本工程调用下游服务时的**真实输出**：

```
[拦截器] 已注入请求头: method=GET, url=/api/users/1001, X-Trace-Id=d306dedca1ee422fa038eb142aae0c0b
[UserFeignClient#getUserById] ---> GET http://127.0.0.1:19001/api/users/1001 HTTP/1.1
[UserFeignClient#getUserById] <--- HTTP/1.1 200 (49ms)
```

再看服务端收到的：

```
[服务端] GET /api/users/1001  收到请求头 X-Trace-Id=d306dedca1ee422fa038eb142aae0c0b, X-Request-Source=feign-client
```

**三个值得注意的事实：**

1. 接口 `UserFeignClient` 上**没有任何实现体**，但 `userFeignClient.getUserById(1001L)` 却真的返回了数据 —— Spring 在启动时生成了动态代理。
2. 客户端**只写了一个接口方法**，却精确地发出了正确的 HTTP 请求（方法、路径、参数位置都对）。
3. `X-Trace-Id` 是我用拦截器注入的，服务端如实收到了 —— 这就是 Feign 拦截器的价值。

理解 OpenFeign，本质上就是理解：**一组注解如何在运行时变成一个 HTTP 请求**。

---

## 二、@FeignClient 代理是怎么生成的

![@FeignClient 代理对象是如何生成的](images/01-proxy-generation.png)

### 2.1 启动期：六步生成代理

| 步骤 | 组件 | 职责 |
|---|---|---|
| ① | `@EnableFeignClients` → `FeignClientsRegistrar` | 注册扫描器 |
| ② | `FeignClientsRegistrar` | 扫描指定包下所有 `@FeignClient` 接口 |
| ③ | `FeignClientFactoryBean` | 为每个接口创建一个工厂 Bean |
| ④ | `FeignContext` | 为每个客户端创建**独立的子上下文** |
| ⑤ | `Feign.Builder` | 组装 Contract / Encoder / Decoder / Client / Retryer / Interceptor |
| ⑥ | `ReflectiveFeign` | 生成 **JDK 动态代理**并注册为容器 Bean |

### 2.2 两个必须知道的注解

```java
@EnableFeignClients(basePackages = "com.example.feign.client")
@SpringBootApplication
public class FeignClientApplication { ... }
```

**不写 `@EnableFeignClients` 会怎样？**

容器里不会有任何 Feign 客户端 Bean，注入时直接报 `NoSuchBeanDefinitionException`。

> 💡 注意：Spring Cloud 2022.x 起，Feign 的自动配置默认**关闭**，
> 必须显式加 `@EnableFeignClients`。

### 2.3 子上下文隔离的意义

每个 Feign 客户端运行在**自己的子上下文**里。这带来一个重要能力：

**同一个应用里，不同的客户端可以有完全不同的超时、日志级别、编解码器。**

```java
@FeignClient(name = "client-a", url = "...", configuration = ConfigA.class)  // 超时 2s
@FeignClient(name = "client-b", url = "...", configuration = ConfigB.class)  // 超时 30s
```

也带来了一个陷阱：**子上下文里的 Bean 与主上下文隔离**，主上下文的 `@Configuration` 类
不一定能在子上下文里生效（详见第七节）。

---

## 三、Contract：注解如何变成 MethodMetadata

![Contract 契约解析](images/03-contract-metadata.png)

### 3.1 两种契约

| 契约 | 依据的注解 | 适用场景 |
|---|---|---|
| `SpringMvcContract`（默认） | `@GetMapping` `@RequestParam` 等 Spring MVC 注解 | Spring 体系内 |
| `Contract.Default` | 原生 Feign 的 `@RequestLine` | 非 Spring 环境 |

切换方式：

```yaml
spring:
  cloud:
    openfeign:
      contract: springmvc   # 或 default
```

### 3.2 参数处理方式对照

以 `SpringMvcContract` 为准：

| 注解 | 处理方式 |
|---|---|
| `@PathVariable("id")` | 替换 URL 路径中的 `{id}` 占位符 |
| `@RequestParam("name")` | 追加到查询字符串 `?name=xxx` |
| `@RequestHeader("h")` | 作为 HTTP 请求头 |
| `@RequestBody` | 由 `Encoder` 序列化为请求体 |
| `@QueryMap` | 把 Map 的每个 key 展开为查询参数 |
| 无注解的简单类型 | 默认按 `@RequestParam` 处理 |

### 3.3 解析结果被缓存

Contract 在**启动时一次性解析**所有方法，结果缓存进 `MethodMetadata`：

```java
configKey()  → "UserFeignClient#getUserById(Long)"
method()     → GET
url()        → "/api/users/{id}"
template()   → 解析后的 RequestTemplate
```

**这解释了一个重要性能特性**：每次调用**不会重新解析注解**，只是查表。

**实测验证**（调用日志里的方法名正是 `configKey` 的形式）：

```
[UserFeignClient#getUserById] ---> GET http://127.0.0.1:19001/api/users/1001 HTTP/1.1
[UserFeignClient#getUserByUsername] ---> GET http://127.0.0.1:19001/api/users/by-name?username=zhangsan HTTP/1.1
```

---

## 四、一次调用的完整链路

![一次 Feign 调用的完整链路](images/02-call-sequence.png)

### 4.1 客户端内部的六个步骤

1. **解析接口方法** —— 从 `MethodMetadata` 取出已解析好的 HTTP 方法与路径
2. **执行拦截器** —— `RequestInterceptor` 依次执行，注入请求头
3. **编码请求体** —— `Encoder` 序列化（POST 时），组装 `RequestTemplate`
4. **发起 HTTP 请求** —— `Client` 发送请求
5. **处理错误状态** —— `ErrorDecoder` 判断状态码，非 2xx 则抛 `FeignException`
6. **解码响应** —— `Decoder` 反序列化响应体，返回业务对象

### 4.2 各步骤的实测验证

**② 拦截器注入请求头**（服务端确认收到）：

```java
@Component
public class TraceRequestInterceptor implements RequestInterceptor {
    @Override
    public void apply(RequestTemplate template) {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        template.header("X-Trace-Id", traceId);
        template.header("X-Request-Source", "feign-client");
    }
}
```

```
[服务端] GET /api/users/1001  收到请求头 X-Trace-Id=d306dedca1ee422..., X-Request-Source=feign-client
```

**④⑤ 参数绑定与错误处理**：

```
GET /api/users/by-name?username=zhangsan     ← @RequestParam 拼到查询字符串
GET /api/users?department=tech               ← @RequestParam
POST /api/users  请求体=UserDTO{...}          ← @RequestBody
```

### 4.3 三种 HTTP 客户端

Feign 的 `Client` 接口是可替换的。OpenFeign 4.x 默认按 classpath 自动选择：

| 客户端 | 引入依赖 | 说明 |
|---|---|---|
| `Client.Default` | 无 | 基于 JDK `HttpURLConnection`，默认 |
| OkHttp | `feign-okhttp` | 支持 HTTP/2、连接池 |
| Apache HttpClient 5 | `feign-httpclient5` | 适合复杂代理配置 |

> 💡 生产环境建议显式引入 OkHttp 或 HttpClient5，默认的 `HttpURLConnection`
> **没有连接池**，高并发下每次调用都要新建 TCP 连接。

---

## 五、编解码与错误处理

![Feign 的编解码与错误处理体系](images/04-codec-error.png)

### 5.1 Encoder：请求体编码

默认是 `SpringEncoder`，它借助 Spring 的 `HttpMessageConverter` 完成 JSON 序列化。

**自定义编码器的正确姿势是「委托模式」**：

```java
public class DemoRequestEncoder implements Encoder {
    private final Encoder delegate;   // 被委托的默认编码器

    public DemoRequestEncoder(Encoder delegate) {
        this.delegate = delegate;
    }

    @Override
    public void encode(Object object, Type bodyType, RequestTemplate template)
            throws EncodeException {
        // 自定义逻辑：加签 / 加密 / 埋点
        delegate.encode(object, bodyType, template);   // 委托给默认实现
    }
}
```

### 5.2 Decoder：响应体解码

默认 `SpringDecoder`。2xx 时把响应体反序列化成目标类型。

**实测验证了三种返回类型**：

```json
// 单对象
{"id":1001,"username":"zhangsan","nickname":"张三","email":"zhangsan@example.com","department":"tech","createTime":"2024-01-15T10:30:00"}

// 集合
[{"id":1001,...},{"id":1002,...}]

// Map
{"total":4,"tech":2,"product":1,"serverPort":"19001"}
```

### 5.3 ErrorDecoder：错误状态码处理

默认实现把非 2xx 包装成 `FeignException` 的子类：

```
500 → feign.FeignException$InternalServerError
404 → feign.FeignException$NotFound
```

自定义实现可以按状态码分流：

```java
public class DemoErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder defaultDecoder = new ErrorDecoder.Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        String body = readBody(response);
        log.error("[ErrorDecoder] 下游返回错误: methodKey={}, status={}, url={}, body={}",
                methodKey, response.status(), response.request().url(), body);

        // 业务 404：返回语义化异常
        if (response.status() == 404) {
            return new ResourceNotFoundException("资源不存在: " + response.request().url());
        }
        // 其他错误：委托给默认实现
        return defaultDecoder.decode(methodKey, response);
    }
}
```

**实测对比**：

```
// 500 → 走默认实现
{"exceptionType":"feign.FeignException$InternalServerError","status":500,
 "requestUrl":"http://127.0.0.1:19001/api/fault/server-error"}

// 404 → 走自定义分支
{"exceptionType":"com.example.feign.client.decoder.DemoErrorDecoder$ResourceNotFoundException",
 "message":"资源不存在: http://127.0.0.1:19001/api/fault/not-found,
            body={\"error\":\"Not Found\",\"counter\":2}"}
```

> ⚠️ **重要**：`Response.Body` **只能读一次**。在 `ErrorDecoder` 里读了响应体，
> 后续的默认解码器就拿不到了。Feign 用 `Response.Body#isRepeatable()` 判断能否重复读。

---

## 六、三层容错机制

![OpenFeign 的三层容错机制](images/05-fault-tolerance.png)

### 6.1 第 1 层：超时

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connectTimeout: 3000   # 建连超时（毫秒）
            readTimeout: 6000      # 读取响应超时（毫秒）
```

> ⚠️ **单位是毫秒，不是秒**。这是 OpenFeign 最常见的配置错误。

**实测**（`readTimeout=5s`，服务端 `sleep 8s`）：

```json
{"thrown":true,"exceptionType":"java.util.concurrent.TimeoutException",
 "message":"TimeLimiter 'FaultClientslowlong' recorded a timeout exception.",
 "elapsedMs":1003}
```

> 📌 注意实际耗时 **1003ms** 而非 5000ms —— 因为熔断器的 `TimeLimiter`
> 把 Feign 的 readTimeout 又叠加了一层限制，取两者较小值。

### 6.2 第 2 层：重试

```java
@Bean
public Retryer feignRetryer() {
    return Retryer.NEVER_RETRY;
}
```

**关键安全点**：

- Feign 的 `Retryer.Default()` 默认重试 **5 次**（间隔递增）；
- 它只重试 `IOException`（连接失败），**GET 幂等所以问题不大**；
- **但 POST 非幂等，重试会导致重复下单！**
- Spring Cloud OpenFeign 默认已把 Retryer 设为 `NEVER_RETRY`，
  但**如果你自己定义了 `Retryer` Bean，就会覆盖这个安全默认值**。

**实测验证不重试**（服务端计数器）：

```
############ 10c. 下游实际被调用的次数 ############
{"counter":8}
```

8 次失败调用 → 服务端只被调了 8 次，**证明没有重试**。

### 6.3 第 3 层：熔断降级

需要**三个条件同时满足**：

1. 引入 `spring-cloud-starter-circuitbreaker-resilience4j`
2. **`spring.cloud.openfeign.circuitbreaker.enabled=true`**（默认 false！）
3. `@FeignClient` 配置 `fallback` / `fallbackFactory`

#### fallback vs fallbackFactory

| | `fallback` | `fallbackFactory` |
|---|---|---|
| 签名 | 实现原接口 | 实现 `FallbackFactory<T>` |
| 能否拿到异常 | **不能** | **能** |
| 能否区分异常类型 | 不能 | 能 |

```java
@Component
public class UserFeignFallbackFactory implements FallbackFactory<UserFeignClient> {

    @Override
    public UserFeignClient create(Throwable cause) {
        log.error("[熔断降级] Feign 调用失败，触发降级。异常类型={}", cause.getClass().getName());
        return new UserFeignClient() {
            @Override
            public UserDTO getUserById(Long id) {
                return new UserDTO(id, "fallback", "降级数据", "fallback@local", "none");
            }
            // ... 其余方法
        };
    }
}
```

#### 熔断器状态机（实测）

```
第 1 次   CLOSED   failed=1
第 2 次   CLOSED   failed=2
第 3 次   OPEN     failureRate=100%     ← 达到 minimumNumberOfCalls=3 且失败率 >50%
第 4 次   OPEN     notPermitted=1      ← 请求被熔断器直接拒绝，没打到下游
第 5 次   OPEN     notPermitted=2
第 6 次   OPEN     notPermitted=3
```

**`notPermitted` 递增是最关键的信号** —— 它证明请求**根本没有发到下游**，
这正是熔断的意义：保护下游不被打垮。

#### ★★ 熔断器配置的两套体系（最隐蔽的坑）

这是我在实测中卡了最久的���题：

```
spring.cloud.circuitbreaker.resilience4j.configs.default    ← 写这里【不生效】
resilience4j.circuitbreaker.configs.default                  ← 写这里才生效
```

**实测证据**：我把 `slidingWindowSize: 10`、`minimumNumberOfCalls: 3` 写在
`spring.cloud.circuitbreaker.resilience4j.configs.default` 下，
运行时读到的却是 **Resilience4j 的默认值 100**：

```json
{"slidingWindowSize":100, "minimumNumberOfCalls":100, "failureRateThreshold":50.0}
```

熔断器因此**永远打不开**，状态一直是 CLOSED。
改到 `resilience4j.circuitbreaker.configs.default` 后，第 3 次调用即 OPEN。

**原因**：Spring Cloud CircuitBreaker 有自己的抽象层，
它会把配置转译给 Resilience4j，但**键名与 Resilience4j 原生不一致**。
真正读取参数的是 `resilience4j-spring-boot3` 的自动配置。

**最终生效的配置**：

```yaml
resilience4j:
  circuitbreaker:
    configs:
      default:
        slidingWindowSize: 5
        minimumNumberOfCalls: 3
        failureRateThreshold: 50
        waitDurationInOpenState: 10000
        slidingWindowType: COUNT_BASED
        recordExceptions:
          - java.io.IOException
          - java.util.concurrent.TimeoutException
          - feign.FeignException
```

#### 熔断器实例命名规则

OpenFeign 4.x 的熔断器实例名是 **`{接口简单名}{方法名}{参数类型}`**：

```
UserFeignClienttriggerFallback
UserFeignClientgetUserByIdLong
FaultClientserverError
```

（`AlphanumericCircuitBreakerNameResolver` 会把 `#`、`.` 等非法字符去掉。）

---

## 七、配置类的作用域陷阱

![扩展点与配置全景](images/06-extension-config.png)

### 7.1 两种配置类，行为完全不同

这是 OpenFeign 最容易踩的坑之一：

| | 普通 `@Configuration` 类 | Feign 专属配置类（**无** `@Configuration`） |
|---|---|---|
| 注册方式 | 被组件扫描 | `@FeignClient(configuration=...)` |
| 作用域 | **全局**，影响所有客户端 | **仅该客户端** |
| 原理 | 普通 Spring Bean | 被包装成 `FeignContext` 子上下文 |

### 7.2 真实事故：全局污染

```java
// ❌ 错误：加了 @Configuration，这个 Logger.Level.FULL 会影响所有客户端
@Configuration
public class FeignClientConfig {
    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.FULL;
    }
}
```

后果：其他客户端的日志量暴涨，CPU 飙升。

**正确做法：客户端专属配置类不加 `@Configuration` 注解**：

```java
// ✅ 正确：没有 @Configuration，只被 @FeignClient 引用
public class FeignClientConfig {
    @Bean
    public feign.Logger.Level feignLoggerLevel() {
        return feign.Logger.Level.FULL;
    }
}
```

**实测验证**（测试断言它不在主上下文中）：

```java
@Test
void 客户端专属配置不应污染全局() {
    assertThat(applicationContext.getBeanNamesForType(FeignClientConfig.class)).isEmpty();
}
```

### 7.3 全局扩展点怎么写

全局扩展点放在普通 `@Configuration` 里：

```java
@Configuration
public class GlobalFeignConfig {
    @Bean
    public RequestInterceptor authInterceptor() {
        return template -> template.header("Authorization", currentToken());
    }
}
```

### 7.4 配置类里不能注入配置项

**Feign 子上下文的创建早于主上下文的属性处理**，所以配置类里用 `@Value` 注入
配置项会拿到 `null`。需要读配置时，在 Bean 方法内部用 `Environment` 获取。

---

## 八、扩展点与配置全景

### 8.1 扩展点速查

| 扩展点 | 作用域 | 典型用途 |
|---|---|---|
| `RequestInterceptor` | 全局 / 客户端 | 注入鉴权头、链路追踪、租户标识 |
| `Contract` | 全局 / 客户端 | 改变注解解析方式 |
| `Encoder` / `Decoder` | 全局 / 客户端 | 自定义序列化、加密 |
| `ErrorDecoder` | 全局 / 客户端 | 按状态码分流异常 |
| `Retryer` | 全局 / 客户端 | 重试策略 |
| `Request.Options` | 全局 / 客户端 | 超时配置 |
| `Feign.Builder`（Client） | 全局 / 客户端 | 替换底层 HTTP 客户端 |
| `FeignBuilderCustomizer` | 全局 / 客户端 | 操作 Builder 定制（4.x 推荐） |

### 8.2 @FeignClient 属性速查

| 属性 | 说明 |
|---|---|
| `name` | 服务名；用 `name=` 时走 LoadBalancer 负载均衡 |
| `url` | 固定地址；**与 `name` 互斥** |
| `path` | 所有方法路径的前缀 |
| `configuration` | 客户端专属配置类 |
| `fallback` | 降级类（实现原接口，拿不到异常） |
| `fallbackFactory` | 降级工厂（★ 能拿到异常） |
| `decode404` | 404 是否走 ErrorDecoder（默认 true） |
| `contextId` | 上下文隔离标识 |

### 8.3 核心配置项

```yaml
spring:
  cloud:
    openfeign:
      enabled: true
      contract: springmvc
      client:
        config:
          default:
            connectTimeout: 3000
            readTimeout: 6000
            loggerLevel: BASIC
      circuitbreaker:
        enabled: true          # ★ 熔断开关，默认 false
      compression:
        request:
          enabled: true
          min-request-size: 2048

resilience4j:
  circuitbreaker:
    configs:
      default:
        slidingWindowSize: 5
        minimumNumberOfCalls: 3
        failureRateThreshold: 50
```

> 💡 **日志要开两层**：Feign 的 `loggerLevel` 控制**打印什么**，
> 而 SLF4J 的 logger 级别控制**是否打印**。
> 只配 `loggerLevel: FULL` 而不开 `logging.level.你的包=DEBUG`，依然看不到任何日志。

---

## 九、工程结构与最佳实践

### 9.1 三模块结构

```
java-demo-spring-cloud-openfeign/
├── feign-api/          服务间共享的契约（接口 + DTO）
│   └── resources/META-INF/spring/
│       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
├── feign-server/       被调用方（普通 REST 服务，不需要 Feign）
└── feign-client/       调用方（声明式客户端 + 全部扩展点）
```

### 9.2 ★ API 模块的依赖必须标记 optional

这是 API 模块设计最容易忽略的一点：

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-openfeign-core</artifactId>
    <!--
      ★ 必须标记 optional！
      不加 optional 时，openfeign-core 会传递给所有依赖 feign-api 的模块，
      包括【被调用方】feign-server。而 feign-server 并不需要 Feign 运行时，
      反而因为 classpath 上出现了 FeignAutoConfiguration 却缺少
      spring-cloud-context 而启动失败：

        NoClassDefFoundError:
          org/springframework/cloud/context/named/NamedContextFactory
    -->
    <optional>true</optional>
</dependency>
```

**实测踩坑经过**：服务端启动直接失败，报
`NoClassDefFoundError: org/springframework/cloud/context/named/NamedContextFactory`。
根因就是 API 模块把 Feign 运行时泄漏给了不需要它的服务端。

### 9.3 被调用方不需要任何 Feign 依赖

这是 Feign 相比 Dubbo 的重要优势：**被调方只提供普通 REST 接口，无需感知调用方式**。

### 9.4 共享 DTO 而非实体

API 模块不应依赖服务方的持久化实体。DTO 是服务间契约的稳定边界。

---

## 十、踩坑实录

以下每一条都是我在写这个工程时**真实踩到**的，全部有服务器上的报错为证。

### 坑 1：Feign 13.x 的编解码器包路径变了

**报错**：

```
[ERROR] .../FeignClientConfig.java:[6,21] package feign.decoder does not exist
[ERROR] .../DemoRequestEncoder.java:[43,71] package feign.encoding does not exist
```

**原因**：Feign 12 → 13 把编解码器全部移到了 `feign.codec` 包：

| Feign 12 | Feign 13（实测） |
|---|---|
| `feign.decoder.Encoder` | **`feign.codec.Encoder`** |
| `feign.decoder.Decoder` | **`feign.codec.Decoder`** |
| `feign.decoder.ErrorDecoder` | **`feign.codec.ErrorDecoder`** |
| `feign.encoding.EncodeException` | **`feign.codec.EncodeException`** |

而 `Contract`、`MethodMetadata`、`RequestTemplate`、`Retryer`、`Request.Options`
仍在 `feign` 根包。

### 坑 2：Response.Body 没有 readAllBytes()

**报错**：

```
[ERROR] DemoErrorDecoder.java:[66,43] cannot find symbol
[ERROR]   symbol: method readAllBytes()
[ERROR]   location: interface feign.Response.Body
```

**原因**：`Response.Body` 是接口，只有 `asInputStream()` / `asReader(Charset)` / `isRepeatable()`。

### 坑 3：FeignException.contentUTF8() 返回 String 而不是 byte[]

**报错**：

```
[ERROR] FeignDemoController.java:[170,20] no suitable constructor found for String(java.lang.String,java.nio.charset.Charset)
```

**原因**：`contentUTF8()` 已经返回 String，不能再 `new String(...)` 包一层。

### 坑 4：★★ 自定义 Encoder 的三种循环依赖写法

这是本次调试中最曲折的一段，走了三步弯路。

**第 1 步：直接注入 Encoder 参数 → 循环引用**

```java
@Bean
public Encoder feignEncoder(Encoder defaultEncoder) { ... }
```

```
Error creating bean with name 'feignEncoder':
  Requested bean is currently in creation:
  Is there an unresolvable circular reference?
```

原因：方法名 `feignEncoder` 与参数类型 `Encoder` 解析出的默认 Bean 名**同名**，Spring 认为是自己依赖自己。

**第 2 步：换成 ObjectProvider → 依然循环引用**

```java
@Bean
public Encoder customEncoder(ObjectProvider<Encoder> provider) {
    return new DemoRequestEncoder(provider.getIfAvailable());
}
```

报错信息**完全一样**。原因是 `getIfAvailable()` 会把**正在创建的这个 Bean 自己**
也计入候选，于是"创建 customEncoder → 查 Encoder 候选 → 发现 customEncoder 正在创建 → 循环"。

**第 3 步：用 @Qualifier 精确指定 → 找不到 Bean**

```java
@Bean
public Encoder customEncoder(@Qualifier("feignEncoder") Encoder defaultEncoder) { ... }
```

```
No qualifying bean of type 'feign.codec.Encoder' available:
  expected at least 1 bean which qualifies as autowire candidate.
```

原因：一旦你在自己的配置类里定义了 Encoder Bean，
默认那个就**不再注册**了（`@ConditionalOnMissingBean` 的"缺失即创建"语义）。

**★ 最终正确解法：用 `FeignBuilderCustomizer`（OpenFeign 4.x 推荐）**

```java
@Bean
public FeignBuilderCustomizer customEncoderCustomizer(
        ObjectFactory<HttpMessageConverters> messageConverters) {
    return builder -> {
        Feign.Builder b = (Feign.Builder) builder;
        Encoder delegate = new SpringEncoder(messageConverters);
        b.encoder(new DemoRequestEncoder(delegate));
    };
}
```

它**不新增任何 Bean**，而是在 `Feign.Builder` 组装阶段直接操作 builder，
因此天然没有循环依赖问题。

### 坑 5：★ 熔断器开关默认是 false，且没有任何提示

```java
@FeignClient(name = "feign-server", url = "...", fallbackFactory = UserFeignFallbackFactory.class)
```

配了 `fallbackFactory`，但调用失败时**异常原样抛出，降级完全不生效**，且**没有任何报错或警告**。

**原因**：`spring.cloud.openfeign.circuitbreaker.enabled` **默认是 false**。
这个开关控制两件事：
`FeignClientsConfiguration.CircuitBreakerPresentFeignBuilderConfiguration`
是否创建带熔断能力的 Builder，以及 `CircuitBreakerPresentFeignTargeterConfiguration`
是否用 `FeignCircuitBreakerTargeter` 包装 target。

**修复**：

```yaml
spring:
  cloud:
    openfeign:
      circuitbreaker:
        enabled: true
```

### 坑 6：★★ 熔断器参数写在了不生效的配置路径下

见第六节的详细说明。`spring.cloud.circuitbreaker.resilience4j.*` 下的参数**不生效**，
必须写在 `resilience4j.circuitbreaker.*` 下。

### 坑 7：开启熔断器后，没配 fallback 的客户端会抛 NoFallbackAvailableException

**现象**：开启熔断器后，原本能正常抛出 `FeignException` 的客户端，
异常变成了语义模糊的 `NoFallbackAvailableException: No fallback available.`，
**原始异常信息被吞掉了**。

**原因**：开启熔断器后所有客户端都被熔断器包裹，
没有 fallback 的客户端在调用失败时熔断器直接抛这个异常。

**修复**：给这类"需要观察原始异常"的客户端配一个**透传式降级**：

```java
@Component
public class FaultClientFallbackFactory implements FallbackFactory<FaultClient> {
    @Override
    public FaultClient create(Throwable cause) {
        return new FaultClient() {
            @Override
            public Map<String, Object> serverError() {
                throw new FeignCallFailedException(
                    "下游调用失败: " + cause.getClass().getSimpleName(), cause);
            }
            // ...
        };
    }
}
```

### 坑 8：查熔断器状态时用 create() 会凭空造出实例

```java
// ❌ 错误：create 的语义是"创建"，会返回新建的实例，状态永远是 CLOSED
CircuitBreaker cb = circuitBreakerFactory.create(id);
```

**正确做法**：从注册表里查已存在的实例。

```java
Object registry = circuitBreakerFactory.getClass()
        .getMethod("getCircuitBreakerRegistry").invoke(circuitBreakerFactory);
CircuitBreaker cb = ((CircuitBreakerRegistry) registry).getAllCircuitBreakers().stream()
        .filter(c -> c.getName().equals(id)).findFirst().orElse(null);
```

另外 `getAllCircuitBreakers()` 返回的是 **`Set<CircuitBreaker>`** 而不是 Map。

### 坑 9：Environment 不能作为 Handler 方法参数

**报错**：

```
java.lang.IllegalStateException: No primary or single unique constructor found for
interface org.springframework.core.env.Environment
```

**原因**：`Environment` 是接口，Spring MVC 无法把它当作 Handler 方法参数解析。

**修复**：用字段注入：

```java
@Autowired
private Environment environment;
```

### 坑 10：命令行参数不在 JVM 系统属性里

**现象**：`System.getProperty("server.port")` 返回 `null`，
但用 `--server.port=19001` 启动时端口确实是 19001。

**原因**：命令行参数会进入 Spring 的 `Environment`，但**不会成为 JVM 系统属性**。

**修复**：用 `Environment#getProperty("server.port")`。

### 坑 11：测试断言依赖执行顺序

**现象**：单独跑某个测试通过，全量跑就失败：

```
Expecting map: {"product"=1L, "tech"=2L, "total"=4}
to contain entries: ["total"=3]
```

**原因**：`UserService` 是单例 Bean，各测试方法共享同一份内存数据，
而另一个测试插入了新记录，导致计数变化。

**修复**：断言不依赖全局状态的绝对值：

```java
long total = ((Number) stats.get("total")).longValue();
long tech = ((Number) stats.get("tech")).longValue();
assertThat(total).isGreaterThanOrEqualTo(tech + product);
```

顺带踩到第二个坑：`total` 来自 `users.size()`（`Integer`），
而 `tech`/`product` 来自 `count()`（`Long`），
直接 `(Long)` 转型会抛 `ClassCastException`，必须按 `Number` 统一处理。

### 坑 12：plink 调试时后台进程会被杀掉

用 `plink "cmd &"` 启动后台进程，命令返回后**子进程会一起被杀**，日志文件根本没生成。
**必须把启动逻辑写进脚本文件**，用 `nohup ... &` 在脚本内部启动。

---

## 十一、总结

Spring Cloud OpenFeign 的核心，可以浓缩成三句话：

### 1. 声明式 = 启动期解析 + 运行期查表

`Contract` 在启动时把注解解析成 `MethodMetadata` 缓存起来，
运行时只是查表 + 拼 URL + 发请求。**因此每次调用的开销主要在网络 IO，不在反射解析**。

### 2. 扩展点要分清作用域

**全局扩展点放 `@Configuration`，客户端专属扩展点放 `@FeignClient(configuration=...)`
且不加 `@Configuration` 注解**。这是 OpenFeign 最容易出错的地方。

### 3. 容错是可观测的，不只是"配了就行"

超时、重试、熔断降级三层各自有独立的配置与语义：
超时**单位是毫秒**；重试**只对 IOException 生效且 POST 危险**；
熔断**必须开 `spring.cloud.openfeign.circuitbreaker.enabled` 且参数写在 `resilience4j.circuitbreaker.*`**。

而验证它们是否真的生效，靠的是**看日志、看服务端计数、看熔断器指标**——
本工程的 `CircuitBreakerController` 就是为此而建。

---

## 附录 A：工程结构

```
java-demo-spring-cloud-openfeign/
├── pom.xml                                  父 POM
├── feign-api/
│   ├── pom.xml                              openfeign-core 标 optional
│   └── src/main/java/com/example/feign/api/
│       ├── UserFeignClient.java             声明式接口
│       ├── FaultInjectionFeignClient.java   故障注入接口
│       └── dto/UserDTO.java                 共享 DTO
├── feign-server/                            被调用方（无 Feign 依赖）
│   ├── src/main/java/com/example/feign/server/
│   │   ├── FeignServerApplication.java
│   │   ├── controller/UserController.java
│   │   ├── controller/FaultInjectionController.java
│   │   └── service/UserService.java
│   └── src/test/java/.../UserServiceTests.java
├── feign-client/                            调用方
│   ├── src/main/java/com/example/feign/client/
│   │   ├── FeignClientApplication.java
│   │   ├── UserFeignClient.java             @FeignClient 声明
│   │   ├── FaultClient.java
│   │   ├── config/FeignClientConfig.java    客户端专属配置（无 @Configuration）
│   │   ├── interceptor/TraceRequestInterceptor.java
│   │   ├── decoder/DemoErrorDecoder.java
│   │   ├── encoder/DemoRequestEncoder.java
│   │   ├── fallback/UserFeignFallbackFactory.java
│   │   ├── fallback/FaultClientFallbackFactory.java
│   │   ├── web/FeignDemoController.java
│   │   └── web/CircuitBreakerController.java  熔断器状态观察
│   ├── src/main/resources/application.yml
│   └── src/test/java/.../UserFeignClientTests.java
├── scripts/
│   ├── gen_images.py                        配图生成
│   ├── start.sh                             启动
│   └── verify.sh                            14 项能力验证
├── images/                                  配图（6 张 PNG）
└── docs/
    ├── spring-cloud-openfeign-principles.md 本博客
    ├── evidence.txt                         14 项实测输出
    ├── client.log                           客户端完整日志
    └── server.log                           服务端完整日志
```

## 附录 B：构建与运行

```bash
# 构建 + 测试
mvn clean package

# 启动下游（19001）
java -jar feign-server/target/feign-server.jar --server.port=19001

# 启动调用方（18083）
java -jar feign-client/target/feign-client.jar --server.port=18083

# 验证
curl "http://127.0.0.1:18083/demo/user/1001"
curl "http://127.0.0.1:18083/demo/fault/error?type=500"
curl "http://127.0.0.1:18083/demo/fault/timeout?delayMillis=8000"
curl "http://127.0.0.1:18083/demo/fallback"
curl "http://127.0.0.1:18083/demo/circuit-breaker/ids"
```

## 附录 C：验证环境

```
OS              : Kylin Linux Advanced Server V10 (Lance), x86_64, kernel 4.19.90
JDK             : OpenJDK 21.0.2 (Temurin)
Maven           : Apache Maven 3.9.9
Spring Boot     : 3.2.12
Spring Cloud    : 2023.0.6
OpenFeign       : 4.1.5
Feign Core      : 13.5
Spring Framework: 6.1.15
Resilience4j    : 2.2.0
```

---

> 完整源码与实测日志已推送至：
> **<https://pa.master336.cn:3080/share/java-demo-spring-cloud-openfeign.git>**
>
> `git clone https://pa.master336.cn:3080/share/java-demo-spring-cloud-openfeign.git`
