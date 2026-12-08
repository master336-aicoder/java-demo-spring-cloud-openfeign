package com.example.feign.client.config;

import feign.Request;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;

/**
 * <b>单个客户端专属的 Feign 配置。</b>
 *
 * <p><b>★★ 最重要的一个知识点：Feign 配置类的"作用域隔离"</b></p>
 * <p>Feign 的配置类有<b>两种</b>，行为完全不同：</p>
 * <table border="1">
 *   <caption>两种配置类的区别</caption>
 *   <tr><th></th><th>普通 {@code @Configuration} 类</th>
 *       <th>Feign 专属配置类（无 {@code @Configuration}）</th></tr>
 *   <tr><td>注册方式</td><td>被组件扫描</td>
 *       <td>在 {@code @FeignClient(configuration=...)} 中指定</td></tr>
 *   <tr><td>作用域</td><td><b>全局</b>，影响所有 Feign 客户端</td>
 *       <td><b>仅该客户端</b></td></tr>
 *   <tr><td>原理</td>
 *       <td>普通 Spring Bean，{@code FeignClientsConfiguration} 会
 *           从父上下文查找它们</td>
 *       <td>被包装成 {@code FeignContext} 子上下文，
 *           注入到该客户端的 {@code Feign.Builder}</td></tr>
 * </table>
 *
 * <p><b>★ 最经典的踩坑：</b>如果你给这个类加上 {@code @Configuration} 注解，
 * 它会被组件扫描到并变成<b>全局</b>配置 —— 于是这个客户端专属的
 * {@code Logger.Level.FULL} 会影响到所有 Feign 客户端，
 * 导致其他客户端日志暴涨、CPU 飙升。</p>
 *
 * <p><b>所以：本类刻意不加 {@code @Configuration} 注解。</b>
 * 它只被 {@code @FeignClient(configuration = FeignClientConfig.class)} 引用。</p>
 *
 * <p>另一个关键点：本类中定义的 {@code @Bean} 方法<b>不能</b>依赖
 * {@code @Value} 注入配置项（如超时时间），因为 Feign 子上下文的创建
 * 早于主上下文的属性处理。需要读配置时，应在 Bean 方法内部用
 * {@code Environment} 获取，或直接用 {@code Request.Options} 的默认值。</p>
 */
public class FeignClientConfig {

    private static final Logger log = LoggerFactory.getLogger(FeignClientConfig.class);

    /**
     * Feign 日志级别。
     *
     * <p><b>级别说明：</b></p>
     * <ul>
     *   <li>{@code NONE} —— 不记录任何日志（默认）；</li>
     *   <li>{@code BASIC} —— 只记录方法、URL、状态码、耗时；</li>
     *   <li>{@code HEADERS} —— 加上请求/响应头；</li>
     *   <li>{@code FULL} —— 加上请求/响应体（<b>生产环境慎用</b>，
     *       会打印敏感信息且日志量巨大）。</li>
     * </ul>
     *
     * <p>注意：即使 Feign 自身级别是 {@code NONE}，
     * 客户端应用仍需开启 {@code logging.level.com.example.feign.client=DEBUG}
     * 才能看到 Feign 的日志输出（Feign 日志走 SLF4J）。</p>
     */
    @Bean
    public feign.Logger.Level feignLoggerLevel() {
        return feign.Logger.Level.FULL;
    }

    /**
     * 重试器。
     *
     * <p><b>★ 重要安全提醒：</b>Feign 默认的 {@code Retryer.Default()} 是
     * <b>会重试</b>的（最多 5 次，间隔 100ms 递增），
     * 且<b>它重试的是 IOException（连接失败）</b>，
     * 对于 GET 是幂等所以问题不大，
     * <b>但对于 POST 等非幂等接口，重试会导致重复下单</b>。</p>
     *
     * <p>Spring Cloud OpenFeign 的 {@code FeignAutoConfiguration}
     * 默认已经把 Retryer 设为 {@code Retryer.NEVER_RETRY}，
     * 但如果你自己定义了 {@code Retryer} Bean，就会覆盖这个安全默认值。</p>
     *
     * <p>这里显式配置为 {@link Retryer#NEVER_RETRY}，
     * 演示"按需开启重试"的做法。</p>
     */
    @Bean
    public Retryer feignRetryer() {
        return Retryer.NEVER_RETRY;
    }

    /**
     * 请求选项（超时配置）。
     *
     * <p><b>★ 超时的单位陷阱：</b>Feign 的 {@code Request.Options}
     * 使用 {@link java.util.concurrent.TimeUnit}，
     * 构造参数顺序是 {@code (connectTimeout, readTimeout, followRedirects)}，
     * 单位由构造方法决定 —— 传 {@code TimeUnit.MILLISECONDS} 才是毫秒。
     * 很多人误以为默认是秒，结果超时变成了几十分钟。</p>
     *
     * <p><b>为什么用 {@code @Bean} 而不是配置文件？</b>
     * 配置文件方式（{@code spring.cloud.openfeign.client.config.*.connectTimeout}）
     * 是全局的；这里演示如何给<b>单个客户端</b>设置不同超时。</p>
     */
    @Bean
    public Request.Options feignRequestOptions() {
        // connectTimeout=2s, readTimeout=5s, followRedirects=true
        return new Request.Options(2, java.util.concurrent.TimeUnit.SECONDS,
                5, java.util.concurrent.TimeUnit.SECONDS,
                true);
    }

    /**
     * 自定义错误解码器。
     *
     * <p>放在客户端专属配置类里 → 只对 {@code UserFeignClient} 生效。</p>
     */
    @Bean
    public ErrorDecoder feignErrorDecoder() {
        return new com.example.feign.client.decoder.DemoErrorDecoder();
    }

    /**
     * 自定义请求编码器 —— 用 {@code FeignBuilderCustomizer} 实现。
     *
     * <p><b>★★ 这里记录了一个非常隐蔽的坑，走了三步弯路。</b></p>
     *
     * <p><b>第 1 步：直接注入 {@code Encoder} 参数 → 循环引用。</b></p>
     * <pre>
     * &#64;Bean
     * public Encoder feignEncoder(Encoder defaultEncoder) { ... }
     * </pre>
     * <p>启动报错：</p>
     * <pre>
     * Error creating bean with name 'feignEncoder':
     *   Requested bean is currently in creation:
     *   Is there an unresolvable circular reference?
     * </pre>
     * <p><b>原因：</b>方法名 {@code feignEncoder} 与参数类型 {@code Encoder}
     * 解析出的默认 Bean 名<b>同名</b>，Spring 认为是自己依赖自己。</p>
     *
     * <p><b>第 2 步：换成 {@code ObjectProvider} → 依然循环引用。</b></p>
     * <pre>
     * &#64;Bean
     * public Encoder customEncoder(ObjectProvider&lt;Encoder&gt; provider) {
     *     return new DemoRequestEncoder(provider.getIfAvailable());
     * }
     * </pre>
     * <p>报错信息完全一样。原因是 {@code getIfAvailable()} 会把
     * <b>正在创建的这个 Bean 自己</b>也计入候选，
     * 于是"创建 customEncoder → 查 Encoder 候选 → 发现 customEncoder 正在创建 → 循环"。</p>
     *
     * <p><b>第 3 步：用 {@code @Qualifier("feignEncoder")} → 找不到 Bean。</b></p>
     * <pre>
     * No qualifying bean of type 'feign.codec.Encoder' available:
     *   expected at least 1 bean which qualifies as autowire candidate.
     *   Dependency annotations: {@Qualifier("feignEncoder")}
     * </pre>
     * <p><b>原因：</b>Feign 客户端运行在<b>独立的子上下文</b>里，
     * 默认 Encoder 虽然由 {@code FeignClientsConfiguration} 定义，
     * 但它在子上下文中的实际 Bean 名与主上下文不同，
     * 且它本身是 {@code @ConditionalOnMissingBean} 条件注册的 ——
     * 一旦你在自己的配置类里定义了 Encoder Bean，
     * 默认那个就<b>不再注册</b>了（"缺失即创建"的语义）。
     * 所以此时容器里只剩你自己定义的那一个，按名字根本找不到。</p>
     *
     * <p><b>★ 最终正确解法：用 {@code FeignBuilderCustomizer}（OpenFeign 4.x 推荐）。</b></p>
     * <p>它不新增任何 Bean，而是在 {@code Feign.Builder} 组装阶段
     * 直接操作 builder，因此：</p>
     * <ul>
     *   <li>没有循环依赖问题；</li>
     *   <li>包装的是 builder 里<b>已经装配好的</b>默认 Encoder（{@code SpringEncoder}），
     *       保留了 HttpMessageConverter 的序列化能力；</li>
     *   <li>作用域正确 —— 放在客户端专属配置类里，只对该客户端生效。</li>
     * </ul>
     */
    @Bean
    public org.springframework.cloud.openfeign.FeignBuilderCustomizer customEncoderCustomizer(
            org.springframework.beans.factory.ObjectFactory<org.springframework.boot.autoconfigure.http.HttpMessageConverters> messageConverters) {
        return builder -> {
            // ★ Feign.Builder#encoder(Encoder) 只是 setter，没有 getter，
            //   取不到 builder 里已装配的默认 Encoder。
            //   这里直接用 Spring Cloud 提供的 SpringEncoder 构造一个委托，
            //   它内部依赖 HttpMessageConverter，序列化能力与默认实现完全一致。
            feign.codec.Encoder delegate = new org.springframework.cloud.openfeign.support.SpringEncoder(messageConverters);
            log.info("[FeignBuilderCustomizer] 包装 Encoder，委托实现={}", delegate.getClass().getSimpleName());
            builder.encoder(new com.example.feign.client.encoder.DemoRequestEncoder(delegate));
        };
    }
}
