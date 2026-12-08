package com.example.feign.client;

import com.example.feign.api.FaultInjectionFeignClient;
import com.example.feign.client.config.FeignClientConfig;
import org.springframework.cloud.openfeign.FeignClient;

/**
 * 故障注入客户端。
 *
 * <p><b>★ 这个客户端的关键配置：</b>它配置了一个<b>透传式</b>的
 * {@code fallbackFactory}（见 {@code FaultClientFallbackFactory}），
 * 它会把原始异常<b>包装后原样抛出</b>。</p>
 *
 * <p><b>为什么不用"完全不配 fallback"：</b>
 * 一旦全局开启 {@code spring.cloud.openfeign.circuitbreaker.enabled=true}，
 * 所有 Feign 客户端都会被熔断器包裹，
 * 此时<b>没有</b> fallback 的客户端在调用失败时会统一抛
 * {@code NoFallbackAvailableException: No fallback available.}，
 * 原始异常（超时 / 404 / 500）就被吞掉了。</p>
 *
 * <p>透传式降级既走通了熔断器链路，又保留了原始异常信息。</p>
 *
 * <p>同时它的超时配置也独立（通过 properties 指定），用于验证
 * "同一应用中不同客户端可以有不同超时"。</p>
 */
@FeignClient(
        name = "fault-client",
        url = "${feign.client.server.url}",
        configuration = FeignClientConfig.class,
        // ★ 配置一个"透传式"降级：把原始异常原样抛出。
        //   否则开启熔断器后，没有 fallback 的客户端会统一抛
        //   NoFallbackAvailableException，原始异常信息就丢了。
        fallbackFactory = com.example.feign.client.fallback.FaultClientFallbackFactory.class
)
public interface FaultClient extends FaultInjectionFeignClient {
}
