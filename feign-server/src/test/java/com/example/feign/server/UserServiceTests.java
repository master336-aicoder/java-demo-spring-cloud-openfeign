package com.example.feign.server;

import com.example.feign.api.dto.UserDTO;
import com.example.feign.server.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 下游服务的测试 —— 被调用方完全不需要 Feign 依赖。
 *
 * <p>这一点本身就是 Feign 相比 Dubbo 的重要优势：
 * 被调方只需提供普通 REST 接口，无需感知调用方的通信方式。</p>
 */
@SpringBootTest
class UserServiceTests {

    @Autowired
    private UserService userService;

    @Test
    void 应该按ID查到用户() {
        UserDTO user = userService.getById(1001L);
        assertThat(user).isNotNull();
        assertThat(user.getUsername()).isEqualTo("zhangsan");
        assertThat(user.getDepartment()).isEqualTo("tech");
    }

    @Test
    void 按ID查不到时应该返回null() {
        assertThat(userService.getById(9999L)).isNull();
    }

    @Test
    void 应该按用户名查到用户() {
        assertThat(userService.getByUsername("lisi")).isNotNull()
                .extracting(UserDTO::getNickname).isEqualTo("李四");
    }

    @Test
    void 应该按部门过滤用户() {
        assertThat(userService.listByDepartment("tech")).hasSize(2);
        assertThat(userService.listByDepartment("product")).hasSize(1);
        assertThat(userService.listByDepartment(null)).hasSize(3);
    }

    @Test
    void 应该创建用户并自动分配ID() {
        UserDTO created = userService.create(new UserDTO(null, "new", "新人", "n@e.com", "ops"));
        assertThat(created.getId()).isNotNull();
        assertThat(created.getCreateTime()).isNotNull();
    }

    @Test
    void 统计信息应该正确() {
        // ★ 注意：UserService 是单例 Bean，各测试方法共享同一份内存数据，
        //   而上面的「创建用户」测试会插入一条新记录，
        //   所以这里【不能】断言绝对值，只能断言相对关系。
        //   这是一个很容易踩的测试设计坑：断言依赖执行顺序 → 测试不稳定。
        java.util.Map<String, Object> stats = userService.stats();
        // total 来自 users.size()（Integer），tech/product 来自 count()（Long），
        // 这里统一按 Number 取值，避免 ClassCastException
        long total = ((Number) stats.get("total")).longValue();
        long tech = ((Number) stats.get("tech")).longValue();
        long product = ((Number) stats.get("product")).longValue();
        assertThat(total).isGreaterThanOrEqualTo(tech + product);
        assertThat(tech).isEqualTo(2);
        assertThat(product).isEqualTo(1);
    }

    @Test
    void 故障计数应该可重置() {
        userService.incrementFaultCounter();
        assertThat(userService.getFaultCounter()).isPositive();
        userService.resetFaultCounter();
        assertThat(userService.getFaultCounter()).isZero();
    }
}
