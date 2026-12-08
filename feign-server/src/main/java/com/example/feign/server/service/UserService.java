package com.example.feign.server.service;

import com.example.feign.api.dto.UserDTO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 用户服务（模拟实现）。
 */
@Service
public class UserService {

    /**
     * 内存用户表。
     */
    private final Map<Long, UserDTO> users = new ConcurrentHashMap<>();

    /**
     * 故障注入计数器 —— 用于验证 Retryer 的重试行为。
     */
    private final AtomicInteger faultCounter = new AtomicInteger(0);

    public UserService() {
        UserDTO u1 = new UserDTO(1001L, "zhangsan", "张三", "zhangsan@example.com", "tech");
        u1.setCreateTime(LocalDateTime.of(2024, 1, 15, 10, 30, 0));
        UserDTO u2 = new UserDTO(1002L, "lisi", "李四", "lisi@example.com", "tech");
        u2.setCreateTime(LocalDateTime.of(2024, 2, 20, 14, 0, 0));
        UserDTO u3 = new UserDTO(1003L, "wangwu", "王五", "wangwu@example.com", "product");
        u3.setCreateTime(LocalDateTime.of(2024, 3, 25, 9, 15, 0));
        users.put(u1.getId(), u1);
        users.put(u2.getId(), u2);
        users.put(u3.getId(), u3);
    }

    public UserDTO getById(Long id) {
        return users.get(id);
    }

    public UserDTO getByUsername(String username) {
        return users.values().stream()
                .filter(u -> u.getUsername().equals(username))
                .findFirst()
                .orElse(null);
    }

    public List<UserDTO> listByDepartment(String department) {
        List<UserDTO> result = new ArrayList<>();
        for (UserDTO user : users.values()) {
            if (department == null || department.isBlank() || department.equals(user.getDepartment())) {
                result.add(user);
            }
        }
        result.sort((a, b) -> a.getId().compareTo(b.getId()));
        return result;
    }

    public UserDTO create(UserDTO user) {
        Long id = user.getId() != null ? user.getId() : 2000L + users.size();
        user.setId(id);
        if (user.getCreateTime() == null) {
            user.setCreateTime(LocalDateTime.now());
        }
        users.put(id, user);
        return user;
    }

    public Map<String, Object> stats() {
        Map<String, Object> stats = new java.util.LinkedHashMap<>();
        stats.put("total", users.size());
        stats.put("tech", users.values().stream().filter(u -> "tech".equals(u.getDepartment())).count());
        stats.put("product", users.values().stream().filter(u -> "product".equals(u.getDepartment())).count());
        return stats;
    }

    public int getFaultCounter() {
        return faultCounter.get();
    }

    public void incrementFaultCounter() {
        faultCounter.incrementAndGet();
    }

    public void resetFaultCounter() {
        faultCounter.set(0);
    }
}
