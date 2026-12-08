package com.example.feign.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 被调用方（下游服务）启动入口。
 *
 * <p>本服务扮演"用户中心"，对调用方暴露 REST 接口。</p>
 *
 * <p><b>★ 一个重要的架构要点：</b>下游服务<b>不需要</b>引入任何 Feign 依赖。
 * Feign 是<b>调用方</b>的客户端工具，服务端只提供普通的 HTTP 接口即可 ——
 * 这正是 RESTful 架构下"服务解耦"的体现，也是 Feign 相比 Dubbo 的优势：
 * 被调方无需感知调用方式。</p>
 */
@SpringBootApplication
public class FeignServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(FeignServerApplication.class, args);
    }
}
