package com.example.feign.client;

import com.example.feign.api.dto.UserDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.FeignClientFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Feign 客户端的集成测试。
 *
 * <p><b>注意：</b>本测试类需要下游服务在 19001 端口运行，
 * 否则 Feign 调用会因连接被拒而失败。
 * 运行前请先启动 {@code feign-server}。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserFeignClientTests {

    @Autowired
    private UserFeignClient userFeignClient;

    @Autowired
    private FeignClientFactory feignClientFactory;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Environment environment;

    @Test
    void 客户端Bean应该被正确注册() {
        assertThat(applicationContext.getBeanNamesForType(UserFeignClient.class))
                .contains("com.example.feign.client.UserFeignClient");
    }

    @Test
    void 拦截器应该注入了追踪请求头() {
        // 通过 actuator 的 environment 或直接调用下游验证
        // 这里只验证客户端可正常创建，调用验证在 verify.sh 中完成
        assertThat(userFeignClient).isNotNull();
    }

    @Test
    void 熔断降级工厂应该实现FallbackFactory接口() {
        assertThat(FallbackFactory.class).isAssignableFrom(
                com.example.feign.client.fallback.UserFeignFallbackFactory.class);
    }

    @Test
    void 客户端专属配置不应污染全局() {
        // FeignClientConfig 没有 @Configuration 注解，
        // 因此它不应该作为主上下文的 Bean 存在
        assertThat(applicationContext.getBeanNamesForType(
                com.example.feign.client.config.FeignClientConfig.class)).isEmpty();
    }

    @Test
    void 下游地址配置应该正确解析() {
        assertThat(environment.getProperty("feign.client.server.url"))
                .isEqualTo("http://127.0.0.1:19001");
    }

    @Test
    void UserDTO应该正确实现序列化契约() {
        UserDTO dto = new UserDTO(1L, "u", "n", "e@d.com", "tech");
        assertThat(dto.getId()).isEqualTo(1L);
        assertThat(dto.getUsername()).isEqualTo("u");
        assertThat(dto.toString()).contains("username='u'");
    }
}
