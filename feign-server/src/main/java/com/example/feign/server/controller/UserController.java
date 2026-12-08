package com.example.feign.server.controller;

import com.example.feign.api.dto.UserDTO;
import com.example.feign.server.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 用户服务 REST 接口（被 Feign 调用的一侧）。
 *
 * <p>本 Controller 会**回显收到的请求头与参数**，
 * 这样就能从服务端日志/响应中验证 Feign 客户端到底发了什么。</p>
 */
@RestController
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;

    /**
     * ★ 用字段注入而非方法参数：
     * {@code Environment} 是接口，Spring MVC 无法把它当作 Handler 方法参数解析
     * （会报 "No primary or single unique constructor found for interface Environment"）。
     */
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.core.env.Environment environment;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 按 ID 查询用户。
     */
    @GetMapping("/api/users/{id}")
    public UserDTO getById(@PathVariable("id") Long id,
                           HttpServletRequest request) {
        log.info("[服务端] GET /api/users/{}  收到请求头 X-Trace-Id={}, X-Request-Source={}",
                id, request.getHeader("X-Trace-Id"), request.getHeader("X-Request-Source"));
        return userService.getById(id);
    }

    /**
     * 按用户名查询用户。
     */
    @GetMapping("/api/users/by-name")
    public UserDTO getByUsername(@RequestParam("username") String username) {
        log.info("[服务端] GET /api/users/by-name?username={}", username);
        return userService.getByUsername(username);
    }

    /**
     * 列出用户。
     */
    @GetMapping("/api/users")
    public java.util.List<UserDTO> list(@RequestParam(value = "department", required = false) String department) {
        log.info("[服务端] GET /api/users?department={}", department);
        return userService.listByDepartment(department);
    }

    /**
     * 创建用户。
     */
    @PostMapping("/api/users")
    public UserDTO create(@RequestBody UserDTO user) {
        log.info("[服务端] POST /api/users  请求体={}", user);
        return userService.create(user);
    }

    /**
     * 统计信息。
     */
    @GetMapping("/api/stats")
    public Map<String, Object> stats() {
        Map<String, Object> stats = new LinkedHashMap<>(userService.stats());
        // ★ 用 Environment 取值，而不是 System.getProperty("server.port")
        //   —— 端口是通过 --server.port=19001 命令行参数传入的，
        //   命令行参数会进入 Spring 的 Environment，但不会成为 JVM 系统属性
        stats.put("serverPort", environment.getProperty("server.port"));
        return stats;
    }
}
