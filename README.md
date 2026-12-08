# java-demo-spring-cloud-openfeign

Spring Cloud OpenFeign 深度实践：可运行示例 + 深度技术博客。

配套博客：**[docs/spring-cloud-openfeign-principles.md](docs/spring-cloud-openfeign-principles.md)**

---

## 一、工程简介

本工程是一个**零外部依赖**（不需要数据库/Redis/Nacos）的 OpenFeign 演示项目，
把 Feign 的每一个关键机制都做成**可观测、可验证**的代码：

- 声明式接口如何生成动态代理
- Contract 契约解析与 MethodMetadata
- 六类扩展点（拦截器 / 错误解码器 / 编码器 / 重试器 / 超时 / 熔断降级）
- 三层容错机制（超时 / 重试 / 熔断）的真实行为
- 配置类的作用域隔离
- 自定义 Starter 式的 API 模块设计

### 技术栈

| 组件 | 版本 |
|---|---|
| JDK | 21.0.2 |
| Spring Boot | 3.2.12 |
| Spring Cloud | 2023.0.6 |
| Spring Cloud OpenFeign | 4.1.5 |
| Feign Core | 13.5 |
| Spring Framework | 6.1.15 |
| Resilience4j | 2.2.0 |
| Maven | 3.9.9 |

### 验证环境

```
OS   : Kylin Linux Advanced Server V10 (Lance), x86_64, kernel 4.19.90
JDK  : OpenJDK 21.0.2
Maven: Apache Maven 3.9.9
```

---

## 二、快速开始

```bash
# 1. 构建 + 测试
mvn clean package

# 2. 启动下游服务（19001）
java -jar feign-server/target/feign-server.jar --server.port=19001

# 3. 启动调用方（18083）
java -jar feign-client/target/feign-client.jar --server.port=18083

# 4. 验证
curl "http://127.0.0.1:18083/demo/user/1001"
curl "http://127.0.0.1:18083/demo/fault/error?type=500"
curl "http://127.0.0.1:18083/demo/fault/timeout?delayMillis=8000"
curl "http://127.0.0.1:18083/demo/fallback"
curl "http://127.0.0.1:18083/demo/circuit-breaker/ids"
```

或使用脚本：

```bash
bash scripts/start.sh      # 启动两个服务并等待就绪
bash scripts/verify.sh     # 14 项能力验证
```

### 端口

| 端口 | 进程 | 说明 |
|---|---|---|
| 19001 | feign-server | 下游被调用方 |
| 18083 | feign-client | 调用方（Feign 客户端所在应用） |

---

## 三、演示的能力清单

`scripts/verify.sh` 覆盖以下 14 项能力，全部为服务器实测结果（见 `docs/evidence.txt`）：

| # | 能力 | 实测结果 |
|---|---|---|
| 1 | 基本调用（@PathVariable） | `{"id":1001,"username":"zhangsan",...}` |
| 2 | @RequestParam 绑定 | `?username=zhangsan` 正确拼接 |
| 3 | 集合类型反序列化 | `[{"id":1001,...},{"id":1002,...}]` |
| 4 | @RequestBody 序列化 | POST 请求体为 JSON |
| 5 | @RequestHeader 绑定 | 服务端收到 `X-Trace-Id=trace-from-controller` |
| 6 | Map 通用返回值 | `{"total":4,"tech":2,"product":1,"serverPort":"19001"}` |
| 7 | 错误解码 500 | `feign.FeignException$InternalServerError` |
| 8 | 错误解码 404 | 自定义 `ResourceNotFoundException`（ErrorDecoder 分流生效） |
| 9 | 超时触发 | `TimeoutException`，elapsedMs=1003 |
| 10 | 无 fallback 客户端 | 异常原样抛出 |
| 10b | 有 fallbackFactory 客户端 | 降级兜底数据 `degraded=true` |
| 10b-2 | 熔断器状态 | CLOSED → OPEN，notPermitted 递增至 3 |
| 10c | 重试行为 | 服务端计数=8，证明 Retryer 未重试 |
| 11 | 请求头透传 | 服务端日志确认收到 X-Trace-Id / X-Request-Source |
| 12 | Feign 日志（FULL） | `---> GET ... <--- HTTP/1.1 200 (49ms)` |
| 13 | Bean 统计 | 391 个 Bean，含全部 Feign 基础设施 |
| 14 | 自定义 ErrorDecoder 日志 | 状态码、URL、响应体完整记录 |

**测试**：13 个测试全部通过（7 服务端 + 6 客户端）。

---

## 四、博客要点速览

- **代理生成原理**：启动期六步生成 JDK 动态代理，运行期查表 + 发请求
- **Contract 解析**：SpringMvcContract vs Contract.Default，参数绑定方式对照
- **一次调用的六步**：解析 → 拦截器 → 编码 → 请求 → 错误处理 → 解码
- **编解码与错误体系**：Encoder 委托模式、ErrorDecoder 分流、Response.Body 只能读一次
- **三层容错**：超时（毫秒）、重试（POST 危险）、熔断（两套配置体系）
- **配置类作用域**：全局 vs 客户端专属，加不加 `@Configuration` 的区别
- **12 个真实踩坑**（附服务器真实报错）

---

## 五、文档

| 文件 | 说明 |
|---|---|
| `docs/spring-cloud-openfeign-principles.md` | 深度技术博客 |
| `docs/evidence.txt` | 14 项能力的服务器实测输出 |
| `docs/client.log` | 客户端完整日志 |
| `docs/server.log` | 服务端完整日志 |
| `images/` | 博客配图（6 张 PNG） |

---

## 六、仓库地址

```
https://pa.master336.cn:3080/share/java-demo-spring-cloud-openfeign.git
```
