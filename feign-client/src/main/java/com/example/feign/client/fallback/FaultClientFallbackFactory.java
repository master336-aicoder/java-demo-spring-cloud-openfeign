package com.example.feign.client.fallback;

import com.example.feign.client.FaultClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 故障注入客户端的降级工厂 —— <b>透传式</b>降级。
 *
 * <p><b>★ 为什么需要这个类：</b></p>
 * <p>开启 {@code spring.cloud.openfeign.circuitbreaker.enabled=true} 后，
 * <b>所有</b> Feign 客户端都会被熔断器包裹。此时如果某个客户端<b>没有</b>配置
 * {@code fallback} / {@code fallbackFactory}，调用失败时熔断器会抛：</p>
 * <pre>
 * org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException:
 *   No fallback available.
 * </pre>
 * <p>也就是说，<b>原始异常被吞掉了</b>，调用方看到的是一个语义模糊的异常。</p>
 *
 * <p>本类的做法是：把原始异常<b>包装后原样抛出</b>，
 * 这样既能验证熔断器链路，又保留了原始异常信息
 * （超时、404、500 各不相同），便于对比观察。</p>
 */
@Component
public class FaultClientFallbackFactory implements FallbackFactory<FaultClient> {

    private static final Logger log = LoggerFactory.getLogger(FaultClientFallbackFactory.class);

    @Override
    public FaultClient create(Throwable cause) {
        log.warn("[故障客户端降级] 原始异常类型={}, 消息={}", cause.getClass().getName(), cause.getMessage());

        return new FaultClient() {

            @Override
            public Map<String, Object> ok() {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> slow(long delayMillis) {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> serverError() {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> notFound() {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> businessError() {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> counter() {
                throw wrap(cause);
            }

            @Override
            public Map<String, Object> reset() {
                throw wrap(cause);
            }
        };
    }

    /**
     * 把原始异常包装成运行时异常抛出，保留 cause 链。
     */
    private RuntimeException wrap(Throwable cause) {
        return new FeignCallFailedException(
                "下游调用失败: " + cause.getClass().getSimpleName()
                        + " — " + cause.getMessage(), cause);
    }

    /**
     * 携带原始异常的运行时异常。
     */
    public static class FeignCallFailedException extends RuntimeException {

        public FeignCallFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
