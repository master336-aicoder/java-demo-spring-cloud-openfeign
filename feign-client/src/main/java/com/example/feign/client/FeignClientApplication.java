package com.example.feign.client;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 调用方启动入口。
 *
 * <p><b>★ 两个关键注解：</b></p>
 * <ol>
 *   <li>{@link EnableFeignClients} —— <b>开启 Feign 客户端扫描</b>。
 *       它通过 {@code @Import(FeignClientsRegistrar.class)} 注册
 *       {@code FeignClientsRegistrar}，后者扫描指定包下所有带
 *       {@code @FeignClient} 的接口，为每个接口生成一个
 *       {@code FeignClientFactoryBean}，最终注册为容器里的 Bean。</li>
 *   <li>{@link SpringBootApplication} —— 隐含 {@code @EnableAutoConfiguration}，
 *       自动配置会加载 {@code FeignAutoConfiguration}，
 *       它负责装配 {@code Client}、{@code Encoder}、{@code Decoder}、
 *       {@code Contract}、{@code Retryer} 等基础设施 Bean。</li>
 * </ol>
 *
 * <p><b>不写 {@code @EnableFeignClients} 会怎样？</b>
 * 容器里不会有任何 Feign 客户端 Bean，注入时直接报
 * {@code NoSuchBeanDefinitionException}。
 * （注意：Spring Cloud 2022.x 起 Feign 的自动配置默认<b>关闭</b>，
 * 必须显式加 {@code @EnableFeignClients}。）</p>
 */
@EnableFeignClients(basePackages = "com.example.feign.client")
@SpringBootApplication
public class FeignClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(FeignClientApplication.class, args);
    }
}
