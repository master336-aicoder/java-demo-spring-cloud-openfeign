package com.example.feign.client.web;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 熔断器状态观察端点。
 *
 * <p><b>用途：</b>直接查看 Feign 客户端对应的熔断器实例状态，
 * 验证熔断是否真的打开（OPEN）、以及失败计数。</p>
 *
 * <p>熔断器实例名默认取自 {@code @FeignClient} 的 {@code name}，
 * 也可以通过 {@code @FeignClient(circuitBreaker = "...")} 显式指定。</p>
 */
@RestController
public class CircuitBreakerController {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreakerController.class);

    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public CircuitBreakerController(CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    /**
     * 查看熔断器状态。
     *
     * @param id 熔断器实例名（默认是 @FeignClient 的 name）
     */
    @GetMapping("/demo/circuit-breaker/state")
    public Map<String, Object> state(@RequestParam(value = "id", defaultValue = "feign-server") String id) {
        Map<String, Object> result = new LinkedHashMap<>();

        CircuitBreaker cb = findCircuitBreaker(id);
        if (cb == null) {
            result.put("found", false);
            result.put("message", "未找到熔断器实例: " + id);
            result.put("availableIds", listAllIds());
            return result;
        }

        result.put("found", true);
        result.put("id", cb.getName());
        result.put("state", cb.getState().name());
        result.put("failureRate", cb.getMetrics().getFailureRate());
        result.put("numberOfFailedCalls", cb.getMetrics().getNumberOfFailedCalls());
        result.put("numberOfSuccessfulCalls", cb.getMetrics().getNumberOfSuccessfulCalls());
        result.put("numberOfNotPermittedCalls", cb.getMetrics().getNumberOfNotPermittedCalls());
        result.put("bufferedCalls", cb.getMetrics().getNumberOfBufferedCalls());
        result.put("slidingWindowSize", cb.getCircuitBreakerConfig().getSlidingWindowSize());
        result.put("minimumNumberOfCalls", cb.getCircuitBreakerConfig().getMinimumNumberOfCalls());
        result.put("failureRateThreshold", cb.getCircuitBreakerConfig().getFailureRateThreshold());

        log.info("[熔断器状态] id={}, state={}, failureRate={}, failed={}, notPermitted={}",
                cb.getName(), cb.getState(), cb.getMetrics().getFailureRate(),
                cb.getMetrics().getNumberOfFailedCalls(),
                cb.getMetrics().getNumberOfNotPermittedCalls());

        return result;
    }

    /**
     * 列出所有熔断器实例。
     */
    @GetMapping("/demo/circuit-breaker/ids")
    public Map<String, Object> ids() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ids", listAllIds());
        return result;
    }

    /**
     * 手动重置熔断器（便于测试反复验证）。
     */
    @GetMapping("/demo/circuit-breaker/reset")
    public Map<String, Object> reset(@RequestParam(value = "id", defaultValue = "feign-server") String id) {
        CircuitBreaker cb = findCircuitBreaker(id);
        Map<String, Object> result = new LinkedHashMap<>();
        if (cb == null) {
            result.put("found", false);
            return result;
        }
        cb.reset();
        result.put("found", true);
        result.put("id", id);
        result.put("state", cb.getState().name());
        return result;
    }

    /**
     * 从工厂中取出熔断器实例。
     *
     * <p><b>★ 关键：不能用 {@code circuitBreakerFactory.create(id)} 来"查"状态</b>，
     * 因为 {@code create} 语义是"<b>创建</b>（或返回已存在的）"，
     * 传一个不存在的 id 会<b>凭空创建一个新实例</b>，
     * 于是查出来的状态永远是 CLOSED、失败数为 0。</p>
     *
     * <p>正确做法是<b>先列出注册表里已有的实例名</b>，
     * 再按名字从注册表里取。</p>
     */
    private CircuitBreaker findCircuitBreaker(String id) {
        // 先在注册表里找已存在的实例
        CircuitBreaker existing = findInRegistry(id);
        if (existing != null) {
            return existing;
        }
        // 找不到就返回 null，而不是 create 一个新的
        log.warn("[熔断器状态] 注册表中不存在实例: {}，当前已有: {}", id, listAllIds());
        return null;
    }

    /**
     * 从 Resilience4j 注册表中按名字查找已存在的熔断器。
     */
    @SuppressWarnings("unchecked")
    private CircuitBreaker findInRegistry(String id) {
        try {
            java.lang.reflect.Method m = circuitBreakerFactory.getClass().getMethod("getCircuitBreakerRegistry");
            Object registry = m.invoke(circuitBreakerFactory);
            if (registry instanceof CircuitBreakerRegistry) {
                return ((CircuitBreakerRegistry) registry).getAllCircuitBreakers().stream()
                        .filter(cb -> cb.getName().equals(id))
                        .findFirst()
                        .orElse(null);
            }
        } catch (Exception e) {
            log.debug("[熔断器状态] 查注册表失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 列出注册表中的所有实例名。
     */
    @SuppressWarnings("unchecked")
    private java.util.List<String> listAllIds() {
        try {
            if (circuitBreakerFactory instanceof CircuitBreakerFactory) {
                Object factory = circuitBreakerFactory;
                java.lang.reflect.Method m = factory.getClass().getMethod("getCircuitBreakerRegistry");
                Object registry = m.invoke(factory);
                if (registry instanceof CircuitBreakerRegistry) {
                    // getAllCircuitBreakers() 返回 Set<CircuitBreaker>（不是 Map）
                    java.util.List<String> names = new java.util.ArrayList<>();
                    for (CircuitBreaker cb : ((CircuitBreakerRegistry) registry).getAllCircuitBreakers()) {
                        names.add(cb.getName());
                    }
                    return names;
                }
            }
        } catch (Exception e) {
            log.debug("[熔断器状态] 列出实例失败: {}", e.getMessage());
        }
        return java.util.List.of();
    }
}
