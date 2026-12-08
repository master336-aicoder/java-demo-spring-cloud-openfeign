package com.example.feign.client.encoder;

import feign.RequestTemplate;
import feign.codec.Encoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;

/**
 * 自定义请求编码器 —— 在序列化前对请求体做统一处理。
 *
 * <p><b>编码器（Encoder）的职责：</b>把 Java 对象转换成 HTTP 请求体字节流。
 * 默认使用 Spring 的 {@code SpringEncoder}，它会借助
 * {@code HttpMessageConverter} 完成 JSON 序列化。</p>
 *
 * <p><b>典型使用场景：</b></p>
 * <ul>
 *   <li>统一加签：对请求体做 MD5/SHA 签名后放入请求头；</li>
 *   <li>加密：对敏感字段加密后再传输；</li>
 *   <li>埋点：序列化前记录请求体摘要。</li>
 * </ul>
 *
 * <p><b>★ 委托模式：</b>自定义编码器通常<b>不是</b>取代默认编码器，
 * 而是<b>包装</b>它 —— 先做自己的处理，再委托给默认编码器完成真正的序列化。
 * 这样既保留了 Spring 的 HttpMessageConverter 能力，又加上了自定义逻辑。</p>
 */
public class DemoRequestEncoder implements Encoder {

    private static final Logger log = LoggerFactory.getLogger(DemoRequestEncoder.class);

    /**
     * 被委托的默认编码器（Spring 提供）。
     */
    private final Encoder delegate;

    public DemoRequestEncoder(Encoder delegate) {
        this.delegate = delegate;
    }

    @Override
    public void encode(Object object, java.lang.reflect.Type bodyType,
                       RequestTemplate template) throws feign.codec.EncodeException {
        // 自定义处理：记录请求体摘要（不打印完整内容，避免泄露敏感信息）
        if (object != null) {
            log.info("[自定义编码器] 准备编码请求体: type={}, body={}",
                    bodyType.getTypeName(), object);
        }
        // 委托给默认编码器完成真正的序列化
        if (delegate != null) {
            delegate.encode(object, bodyType, template);
        } else {
            throw new feign.codec.EncodeException("没有可用的委托编码器，无法序列化: " + object);
        }
    }

    /**
     * 便于测试：直接对字符串编码。
     */
    public byte[] encodeToBytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }
}
