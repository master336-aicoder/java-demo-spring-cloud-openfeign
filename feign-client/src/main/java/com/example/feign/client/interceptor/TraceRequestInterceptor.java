package com.example.feign.client.interceptor;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 请求拦截器 —— 给所有 Feign 请求统一注入公共请求头。
 *
 * <p><b>★ 这是 Feign 最高频的扩展点。</b>典型用途：</p>
 * <ul>
 *   <li>注入链路追踪 ID（{@code X-Trace-Id}）—— 实现全链路追踪；</li>
 *   <li>注入认证信息（{@code Authorization}）—— 统一鉴权；</li>
 *   <li>注入租户/来源标识；</li>
 *   <li>透传请求上下文中的数据（如网关传来的用户信息）。</li>
 * </ul>
 *
 * <p><b>★ 全局拦截器 vs 客户端专属拦截器：</b></p>
 * <ul>
 *   <li>全局：在 {@code @Configuration} 类里定义 {@code RequestInterceptor} Bean，
 *       对<b>所有</b> Feign 客户端生效；</li>
 *   <li>专属：在 {@code @FeignClient(configuration=...)} 指定的配置类里定义，
 *       只对该客户端生效。</li>
 * </ul>
 * <p>本类用 {@code @Component} 注册，因此是<b>全局</b>拦截器。</p>
 *
 * <p><b>注意执行时机：</b>拦截器在<b>每次请求发送前</b>被调用，
 * 也就是每个方法调用一次。它可以读取当前线程的请求上下文
 * （通过 {@code RequestContextHolder}）。</p>
 */
@Component
public class TraceRequestInterceptor implements RequestInterceptor {

    private static final Logger log = LoggerFactory.getLogger(TraceRequestInterceptor.class);

    @Override
    public void apply(RequestTemplate template) {
        // 生成链路追踪 ID
        String traceId = UUID.randomUUID().toString().replace("-", "");

        // 注入公共请求头
        template.header("X-Trace-Id", traceId);
        template.header("X-Request-Source", "feign-client");

        log.info("[拦截器] 已注入请求头: method={}, url={}, X-Trace-Id={}",
                template.method(), template.url(), traceId);
    }
}
