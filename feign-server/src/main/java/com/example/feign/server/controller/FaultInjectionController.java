package com.example.feign.server.controller;

import com.example.feign.server.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 故障注入接口 —— 触发各种异常场景以验证 OpenFeign 的容错行为。
 */
@RestController
public class FaultInjectionController {

    private static final Logger log = LoggerFactory.getLogger(FaultInjectionController.class);

    private final UserService userService;

    public FaultInjectionController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 正常返回。
     */
    @GetMapping("/api/fault/ok")
    public Map<String, Object> ok() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("counter", userService.getFaultCounter());
        return result;
    }

    /**
     * 慢响应 —— 用于触发客户端 ReadTimeout。
     *
     * <p>注意：这里用 {@code Thread.sleep} 而非异步，
     * 因为需要让服务端线程真的占住，客户端才能读超时。</p>
     */
    @GetMapping("/api/fault/slow")
    public Map<String, Object> slow(@RequestParam("delayMillis") long delayMillis) {
        log.info("[故障注入] slow 休眠 {} ms", delayMillis);
        try {
            Thread.sleep(delayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "slow-ok");
        result.put("delayMillis", delayMillis);
        result.put("counter", userService.getFaultCounter());
        return result;
    }

    /**
     * 返回 500 —— 触发 Feign 的 ErrorDecoder。
     */
    @GetMapping("/api/fault/server-error")
    public ResponseEntity<Map<String, Object>> serverError() {
        userService.incrementFaultCounter();
        log.info("[故障注入] 返回 500，当前调用计数={}", userService.getFaultCounter());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "Internal Server Error");
        body.put("counter", userService.getFaultCounter());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    /**
     * 返回 404 —— ErrorDecoder 的另一种分支。
     */
    @GetMapping("/api/fault/not-found")
    public ResponseEntity<Map<String, Object>> notFound() {
        userService.incrementFaultCounter();
        log.info("[故障注入] 返回 404，当前调用计数={}", userService.getFaultCounter());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "Not Found");
        body.put("counter", userService.getFaultCounter());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * 抛业务异常 —— 用于验证熔断降级。
     */
    @GetMapping("/api/fault/business-error")
    public Map<String, Object> businessError() {
        userService.incrementFaultCounter();
        log.info("[故障注入] 抛业务异常，当前调用计数={}", userService.getFaultCounter());
        throw new IllegalStateException("业务处理失败：库存不足");
    }

    /**
     * 查询调用计数 —— 验证 Retryer 是否重试。
     */
    @GetMapping("/api/fault/counter")
    public Map<String, Object> counter() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("counter", userService.getFaultCounter());
        return result;
    }

    /**
     * 重置计数。
     */
    @PostMapping("/api/fault/reset")
    public Map<String, Object> reset() {
        userService.resetFaultCounter();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("counter", userService.getFaultCounter());
        result.put("message", "已重置");
        return result;
    }
}
