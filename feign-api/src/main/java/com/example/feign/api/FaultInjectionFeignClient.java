package com.example.feign.api;

import java.util.Map;

/**
 * 故障注入接口 —— 用于实测 OpenFeign 的容错机制。
 *
 * <p>这些接口专门用来触发异常场景，从而验证：</p>
 * <ul>
 *   <li>超时（{@code ConnectTimeout} / {@code ReadTimeout}）；</li>
 *   <li>HTTP 错误状态码 → {@code ErrorDecoder} 的处理；</li>
 *   <li>业务异常 → 熔断降级（Fallback）；</li>
 *   <li>Retryer 的重试行为。</li>
 * </ul>
 */
public interface FaultInjectionFeignClient {

    /**
     * 正常返回。
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/ok")
    Map<String, Object> ok();

    /**
     * 触发读取超时（服务端 sleep 超过客户端 readTimeout）。
     *
     * @param delayMillis 服务端休眠毫秒数
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/slow")
    Map<String, Object> slow(@org.springframework.web.bind.annotation.RequestParam("delayMillis") long delayMillis);

    /**
     * 返回 500 状态码 —— 触发 ErrorDecoder。
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/server-error")
    Map<String, Object> serverError();

    /**
     * 返回 404 状态码 —— 触发 ErrorDecoder 的另一种分支。
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/not-found")
    Map<String, Object> notFound();

    /**
     * 触发业务异常（抛 RuntimeException）—— 用于验证熔断降级。
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/business-error")
    Map<String, Object> businessError();

    /**
     * 统计调用次数 —— 用于验证 Retryer 是否真的重试了。
     */
    @org.springframework.web.bind.annotation.GetMapping("/api/fault/counter")
    Map<String, Object> counter();

    /**
     * 重置计数器。
     */
    @org.springframework.web.bind.annotation.PostMapping("/api/fault/reset")
    Map<String, Object> reset();
}
