package com.example.feign.api;

import com.example.feign.api.dto.UserDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * 用户服务声明式客户端接口。
 *
 * <p><b>★ Feign 声明式接口的核心思想：</b></p>
 * <p>开发者只声明"要调什么"（HTTP 方法 + 路径 + 参数），
 * 框架在运行时生成代理对象，负责拼 URL、组装请求体、序列化/反序列化、
 * 发起 HTTP 调用、解析响应。调用方写代码像调本地方法一样自然。</p>
 *
 * <p><b>关于 HTTP 注解：</b>本接口使用 Spring MVC 的注解
 * （{@code @GetMapping} 等），因为 Spring Cloud OpenFeign 默认的
 * {@code SpringMvcContract} 就是基于 Spring MVC 注解解析的。
 * 如果使用原生 Feign，则应写 {@code @RequestLine("GET /users/{id}")}。</p>
 *
 * <p><b>关于参数绑定：</b>SpringMvcContract 支持 Spring MVC 的全部参数绑定语义：</p>
 * <ul>
 *   <li>{@code @PathVariable} → 拼进 URL 路径；</li>
 *   <li>{@code @RequestParam} → 拼成查询字符串；</li>
 *   <li>{@code @RequestHeader} → 请求头；</li>
 *   <li>{@code @RequestBody} → 请求体（由 Encoder 序列化）；</li>
 *   <li>无注解的简单类型 → 默认按 {@code @RequestParam} 处理。</li>
 * </ul>
 */
public interface UserFeignClient {

    /**
     * 按 ID 查询用户。
     *
     * <p>生成的 HTTP 请求：{@code GET /api/users/1001}</p>
     */
    @GetMapping("/api/users/{id}")
    UserDTO getUserById(@PathVariable("id") Long id);

    /**
     * 按用户名查询用户。
     *
     * <p>生成的 HTTP 请求：{@code GET /api/users/by-name?username=zhangsan}</p>
     */
    @GetMapping("/api/users/by-name")
    UserDTO getUserByUsername(@RequestParam("username") String username);

    /**
     * 查询部门下的所有用户。
     *
     * <p>生成的 HTTP 请求：{@code GET /api/users?department=tech}</p>
     */
    @GetMapping("/api/users")
    List<UserDTO> listByDepartment(@RequestParam(value = "department", required = false) String department);

    /**
     * 创建用户。
     *
     * <p>生成的 HTTP 请求：{@code POST /api/users}，请求体为 JSON。</p>
     */
    @PostMapping("/api/users")
    UserDTO createUser(@RequestBody UserDTO user);

    /**
     * 带自定义请求头的调用。
     *
     * <p>生成的 HTTP 请求：{@code GET /api/users/1001} 且携带 {@code X-Trace-Id} 头。
     * 实际生产中这类头通常由 {@code RequestInterceptor} 统一注入，
     * 而不是写在接口方法上。</p>
     */
    @GetMapping("/api/users/{id}")
    UserDTO getUserWithTrace(@PathVariable("id") Long id,
                             @RequestHeader("X-Trace-Id") String traceId);

    /**
     * 返回 Map 的调用（演示通用类型解码）。
     */
    @GetMapping("/api/stats")
    Map<String, Object> getStats();
}
