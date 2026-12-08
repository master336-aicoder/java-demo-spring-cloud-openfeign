package com.example.feign.client.decoder;

import feign.Response;
import feign.codec.ErrorDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 错误解码器 —— 自定义 HTTP 错误状态码的处理方式。
 *
 * <p><b>★ 默认行为：</b>Feign 默认的 {@code ErrorDecoder.Default} 会把
 * 非 2xx 响应包装成 {@code feign.FeignException}，
 * 其中包含状态码、响应体、请求方法与 URL。</p>
 *
 * <p><b>自定义的价值：</b></p>
 * <ul>
 *   <li>把下游的业务错误码解析成结构化异常，便于上层处理；</li>
 *   <li>对特定状态码做特殊处理（如 404 返回语义化异常而不是笼统的 FeignException）；</li>
 *   <li>统一记录错误日志（默认行为不会打印响应体）。</li>
 * </ul>
 *
 * <p><b>★ 与 {@code decode404} 的关系：</b>
 * {@code @FeignClient(decode404 = true)}（默认值）会让 404 也走 ErrorDecoder；
 * 设为 {@code false} 时，404 会返回空响应体而不是抛异常。</p>
 */
public class DemoErrorDecoder implements ErrorDecoder {

    private static final Logger log = LoggerFactory.getLogger(DemoErrorDecoder.class);

    private final ErrorDecoder defaultDecoder = new ErrorDecoder.Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        String body = readBody(response);

        log.error("[ErrorDecoder] 下游返回错误: methodKey={}, status={}, url={}, body={}",
                methodKey, response.status(), response.request().url(), body);

        // 业务 404：返回语义化异常，便于上层区分"资源不存在"
        if (response.status() == 404) {
            return new ResourceNotFoundException(
                    "资源不存在: " + response.request().url() + ", body=" + body);
        }

        // 其他错误：委托给默认实现，保留 FeignException 的完整信息
        return defaultDecoder.decode(methodKey, response);
    }

    /**
     * 安全地读取响应体。
     *
     * <p><b>★ 关键知识点：{@code Response.Body} 只能读一次。</b>
     * {@code response.body()} 返回的是一个流包装，读取后流就耗尽了。
     * 如果 ErrorDecoder 读了它，后续的默认解码器（或 FeignException 构造）
     * 就再也拿不到响应体了。</p>
     *
     * <p>Feign 的 {@code Response.Body#isRepeatable()} 正是用来判断
     * "这个体能否被重复读取"：
     * <ul>
     *   <li>返回 {@code true}（如基于字节数组的 body）→ 可以放心读；</li>
     *   <li>返回 {@code false}（如基于网络流的 body）→ 读了就无法复原。</li>
     * </ul>
     *
     * <p>本实现读取响应体仅用于<b>日志记录</b>。</p>
     */
    private String readBody(Response response) {
        Response.Body body = response.body();
        if (body == null) {
            return "";
        }
        try (InputStream in = body.asInputStream()) {
            byte[] bytes = in.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "<读取失败: " + e.getMessage() + ">";
        }
    }

    /**
     * 业务语义化的"资源不存在"异常。
     */
    public static class ResourceNotFoundException extends RuntimeException {

        public ResourceNotFoundException(String message) {
            super(message);
        }
    }
}
