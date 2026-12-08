package com.example.feign.client.web;

import com.example.feign.api.dto.UserDTO;
import com.example.feign.client.FaultClient;
import com.example.feign.client.UserFeignClient;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对外暴露验证接口 —— 通过 HTTP 调用即可验证 OpenFeign 的各项行为。
 */
@RestController
public class FeignDemoController {

    private static final Logger log = LoggerFactory.getLogger(FeignDemoController.class);

    private final UserFeignClient userFeignClient;

    private final FaultClient faultClient;

    public FeignDemoController(UserFeignClient userFeignClient, FaultClient faultClient) {
        this.userFeignClient = userFeignClient;
        this.faultClient = faultClient;
    }

    /**
     * 按 ID 查询 —— 验证基本调用与参数绑定。
     */
    @GetMapping("/demo/user/{id}")
    public UserDTO getUser(@org.springframework.web.bind.annotation.PathVariable("id") Long id) {
        return userFeignClient.getUserById(id);
    }

    /**
     * 按用户名查询 —— 验证 {@code @RequestParam} 绑定。
     */
    @GetMapping("/demo/user/by-name")
    public UserDTO getUserByName(@RequestParam("username") String username) {
        return userFeignClient.getUserByUsername(username);
    }

    /**
     * 列出用户 —— 验证集合类型的反序列化。
     */
    @GetMapping("/demo/users")
    public List<UserDTO> listUsers(@RequestParam(value = "department", required = false) String department) {
        return userFeignClient.listByDepartment(department);
    }

    /**
     * 创建用户 —— 验证 {@code @RequestBody} 序列化。
     */
    @PostMapping("/demo/user")
    public UserDTO createUser(@RequestBody UserDTO user) {
        return userFeignClient.createUser(user);
    }

    /**
     * 带追踪头的调用 —— 验证 {@code @RequestHeader} 绑定。
     */
    @GetMapping("/demo/user/{id}/trace")
    public UserDTO getUserWithTrace(@org.springframework.web.bind.annotation.PathVariable("id") Long id) {
        return userFeignClient.getUserWithTrace(id, "trace-from-controller");
    }

    /**
     * 通用 Map 返回值。
     */
    @GetMapping("/demo/stats")
    public Map<String, Object> stats() {
        return userFeignClient.getStats();
    }

    /**
     * 验证错误解码：捕获 FeignException 并返回其关键信息。
     */
    @GetMapping("/demo/fault/error")
    public Map<String, Object> triggerError(@RequestParam(value = "type", defaultValue = "500") String type) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            if ("404".equals(type)) {
                result.put("result", faultClient.notFound());
            } else {
                result.put("result", faultClient.serverError());
            }
            result.put("thrown", false);
        } catch (FeignException e) {
            result.put("thrown", true);
            result.put("exceptionType", e.getClass().getName());
            result.put("status", e.status());
            result.put("requestMethod", e.request() == null ? null : e.request().httpMethod());
            result.put("requestUrl", e.request() == null ? null : e.request().url());
            result.put("body", readBody(e));
        } catch (Exception e) {
            result.put("thrown", true);
            // 降级工厂包装过的异常，取 cause 才是原始异常
            Throwable root = unwrap(e);
            result.put("exceptionType", root.getClass().getName());
            result.put("message", root.getMessage());
            result.put("wrappedBy", e.getClass().getSimpleName());
        }
        return result;
    }

    /**
     * 解包：降级工厂会把原始异常包在 FeignCallFailedException 里，
     * 这里取出最底层的原始异常，便于观察真实错误类型。
     */
    private Throwable unwrap(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t;
    }

    /**
     * 验证超时。
     */
    @GetMapping("/demo/fault/timeout")
    public Map<String, Object> triggerTimeout(@RequestParam(value = "delayMillis", defaultValue = "8000") long delayMillis) {
        Map<String, Object> result = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        try {
            result.put("result", faultClient.slow(delayMillis));
            result.put("thrown", false);
        } catch (Exception e) {
            result.put("thrown", true);
            Throwable root = unwrap(e);
            result.put("exceptionType", root.getClass().getName());
            result.put("message", root.getMessage());
        }
        result.put("elapsedMs", System.currentTimeMillis() - start);
        return result;
    }

    /**
     * 验证熔断降级。
     */
    @GetMapping("/demo/fault/circuit-breaker")
    public Map<String, Object> triggerCircuitBreaker() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            result.put("result", faultClient.businessError());
            result.put("thrown", false);
        } catch (Exception e) {
            result.put("thrown", true);
            result.put("exceptionType", e.getClass().getName());
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 验证熔断降级 —— 该客户端配置了 fallbackFactory，
     * 调用失败时不会抛异常，而是返回兜底数据。
     */
    @GetMapping("/demo/fallback")
    public Map<String, Object> triggerFallback() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            Map<String, Object> data = userFeignClient.triggerFallback();
            result.put("thrown", false);
            result.put("data", data);
            result.put("isDegraded", data.get("degraded"));
        } catch (Exception e) {
            result.put("thrown", true);
            Throwable root = unwrap(e);
            result.put("exceptionType", root.getClass().getName());
            result.put("message", root.getMessage());
        }
        return result;
    }

    /**
     * 查询故障调用计数（验证重试行为）。
     */
    @GetMapping("/demo/fault/counter")
    public Map<String, Object> counter() {
        return faultClient.counter();
    }

    /**
     * 重置故障计数。
     */
    @PostMapping("/demo/fault/reset")
    public Map<String, Object> reset() {
        return faultClient.reset();
    }

    /**
     * 安全读取 FeignException 的响应体。
     */
    private String readBody(FeignException e) {
        try {
            // ★ contentUTF8() 返回的是 String（Feign 13.x 实测），
            //   不是 byte[]，所以不能再 new String(...) 包一层
            return e.contentUTF8();
        } catch (Exception ex) {
            return "<读取失败>";
        }
    }
}
