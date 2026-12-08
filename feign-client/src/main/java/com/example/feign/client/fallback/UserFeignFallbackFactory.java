package com.example.feign.client.fallback;

import com.example.feign.client.UserFeignClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 熔断降级工厂。
 *
 * <p><b>★ 为什么用 {@code FallbackFactory} 而不是 {@code fallback}：</b></p>
 * <table border="1">
 *   <caption>两种降级方式对比</caption>
 *   <tr><th></th><th>{@code fallback}</th><th>{@code fallbackFactory}</th></tr>
 *   <tr><td>签名</td><td>实现原接口</td><td>实现 {@code FallbackFactory<T>}</td></tr>
 *   <tr><td>能否拿到异常</td><td><b>不能</b></td><td><b>能</b>（{@code create(Throwable cause)}）</td></tr>
 *   <tr><td>能否区分异常类型</td><td>不能</td><td>能</td></tr>
 * </table>
 *
 * <p>能拿到异常非常关键 —— 可以对"下游 500"和"网络超时"采取不同的降级策略，
 * 或者把异常信息记入监控。</p>
 *
 * <p><b>★ 降级的前提：</b>必须引入
 * {@code spring-cloud-starter-circuitbreaker-resilience4j}，
 * 否则 Feign 不会启用熔断，{@code fallbackFactory} 完全不生效。</p>
 */
@Component
public class UserFeignFallbackFactory implements FallbackFactory<UserFeignClient> {

    private static final Logger log = LoggerFactory.getLogger(UserFeignFallbackFactory.class);

    @Override
    public UserFeignClient create(Throwable cause) {
        log.error("[熔断降级] Feign 调用失败，触发降级。异常类型={}, 消息={}",
                cause.getClass().getName(), cause.getMessage());

        return new UserFeignClient() {

            @Override
            public com.example.feign.api.dto.UserDTO getUserById(Long id) {
                log.warn("[熔断降级] getUserById({}) 返回兜底数据", id);
                return fallbackUser(id);
            }

            @Override
            public com.example.feign.api.dto.UserDTO getUserByUsername(String username) {
                log.warn("[熔断降级] getUserByUsername({}) 返回兜底数据", username);
                return fallbackUser(-1L);
            }

            @Override
            public List<com.example.feign.api.dto.UserDTO> listByDepartment(String department) {
                log.warn("[熔断降级] listByDepartment({}) 返回空列表", department);
                return List.of();
            }

            @Override
            public com.example.feign.api.dto.UserDTO createUser(com.example.feign.api.dto.UserDTO user) {
                log.warn("[熔断降级] createUser({}) 返回兜底数据", user);
                com.example.feign.api.dto.UserDTO fallback =
                        new com.example.feign.api.dto.UserDTO(-1L, "fallback", "降级数据", "fallback@local", "none");
                return fallback;
            }

            @Override
            public com.example.feign.api.dto.UserDTO getUserWithTrace(Long id, String traceId) {
                log.warn("[熔断降级] getUserWithTrace({}, {}) 返回兜底数据", id, traceId);
                return fallbackUser(id);
            }

            @Override
            public Map<String, Object> getStats() {
                log.warn("[熔断降级] getStats() 返回兜底数据");
                return Map.of("degraded", true, "reason", "circuit breaker open");
            }

            @Override
            public Map<String, Object> triggerFallback() {
                log.warn("[熔断降级] triggerFallback() 返回兜底数据");
                return Map.of("degraded", true, "fallback", true,
                        "reason", "下游调用失败，已降级");
            }
        };
    }

    private com.example.feign.api.dto.UserDTO fallbackUser(Long id) {
        return new com.example.feign.api.dto.UserDTO(id, "fallback", "降级数据", "fallback@local", "none");
    }
}
