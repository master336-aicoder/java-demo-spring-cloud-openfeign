package com.example.feign.client;

import com.example.feign.api.dto.UserDTO;
import com.example.feign.client.config.FeignClientConfig;
import com.example.feign.client.fallback.UserFeignFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * Feign 客户端声明。
 *
 * <p><b>★ {@code @FeignClient} 各属性的含义（OpenFeign 4.1.5 实测）：</b></p>
 * <table border="1">
 *   <caption>属性说明</caption>
 *   <tr><th>属性</th><th>说明</th></tr>
 *   <tr><td>{@code name}</td>
 *       <td>服务名。<b>作为 {@code name=} 时会启用 Spring Cloud LoadBalancer</b>，
 *           从注册中心或静态配置解析实例；作为 {@code url=} 时直接指向固定地址。</td></tr>
 *   <tr><td>{@code url}</td>
 *       <td>固定地址。指定后 {@code name} 仅用于 Bean 命名与配置隔离，
 *           <b>不会</b>走负载均衡。</td></tr>
 *   <tr><td>{@code path}</td>
 *       <td>所有方法路径的前缀。</td></tr>
 *   <tr><td>{@code configuration}</td>
 *       <td>该客户端专属的配置类。<b>★ 最常见的踩坑</b>：
 *           如果这个类同时被 {@code @Configuration} 标注且被组件扫描到，
 *           它就会变成<b>全局配置</b>影响所有客户端。</td></tr>
 *   <tr><td>{@code fallbackFactory}</td>
 *       <td>降级工厂，可拿到触发降级的异常（比 {@code fallback} 更强大）。</td></tr>
 *   <tr><td>{@code decode404}</td>
 *       <td>是否让 404 也走 {@code ErrorDecoder}（默认 true）。</td></tr>
 * </table>
 *
 * <p><b>★ 关于 {@code name} 与 {@code url} 的互斥性：</b>
 * 两者<b>不能同时指定</b>，否则启动时报
 * {@code IllegalStateException: Either 'url' or 'name' can be specified, but not both}。</p>
 *
 * <p>本接口的方法与 {@code com.example.feign.api.UserFeignClient} 保持一致，
 * 但作为独立声明而非继承 —— 继承虽然可行，但会让
 * {@code @FeignClient} 接口的方法签名分散在两个类里，可读性更差。</p>
 */
@FeignClient(
        name = "feign-server",
        url = "${feign.client.server.url}",
        configuration = FeignClientConfig.class,
        fallbackFactory = UserFeignFallbackFactory.class
)
public interface UserFeignClient {

    /**
     * 按 ID 查询用户 → {@code GET /api/users/1001}
     */
    @GetMapping("/api/users/{id}")
    UserDTO getUserById(@PathVariable("id") Long id);

    /**
     * 按用户名查询用户 → {@code GET /api/users/by-name?username=xxx}
     */
    @GetMapping("/api/users/by-name")
    UserDTO getUserByUsername(@RequestParam("username") String username);

    /**
     * 列出用户 → {@code GET /api/users?department=tech}
     */
    @GetMapping("/api/users")
    List<UserDTO> listByDepartment(@RequestParam(value = "department", required = false) String department);

    /**
     * 创建用户 → {@code POST /api/users}，请求体 JSON
     */
    @PostMapping("/api/users")
    UserDTO createUser(@RequestBody UserDTO user);

    /**
     * 带自定义请求头的调用。
     */
    @GetMapping("/api/users/{id}")
    UserDTO getUserWithTrace(@PathVariable("id") Long id,
                             @RequestHeader("X-Trace-Id") String traceId);

    /**
     * 通用类型返回值。
     */
    @GetMapping("/api/stats")
    Map<String, Object> getStats();

    /**
     * 触发降级的方法 —— 调用下游必然返回 500 的接口。
     *
     * <p>本客户端配置了 {@code fallbackFactory = UserFeignFallbackFactory.class}，
     * 所以当调用失败时，异常会被捕获并转成降级数据，
     * <b>不会</b>抛给调用方。</p>
     *
     * <p>对比 {@link FaultClient}：它<b>没有</b>配置 fallback，
     * 所以异常会原样抛出，可以观察到 FeignException 的真实形态。</p>
     */
    @GetMapping("/api/fault/server-error")
    Map<String, Object> triggerFallback();
}
