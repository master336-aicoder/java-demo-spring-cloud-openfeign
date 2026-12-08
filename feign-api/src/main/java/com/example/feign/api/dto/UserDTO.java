package com.example.feign.api.dto;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户 DTO。
 *
 * <p><b>为什么 DTO 要实现 {@link Serializable}：</b></p>
 * <ul>
 *   <li>Feign 默认使用 Jackson 做 JSON 序列化，DTO 其实不需要 Serializable；</li>
 *   <li>但如果换成 Hessian2 / FST 等二进制序列化协议，就必须实现；</li>
 *   <li>实现它是无害的，且为将来切换协议留了余地。</li>
 * </ul>
 *
 * <p><b>DTO 与实体分离的价值：</b>API 模块不应依赖服务方的持久化实体，
 * 否则服务端改字段就会破坏调用方。DTO 是"服务间契约的稳定边界"。</p>
 */
public class UserDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String nickname;

    private String email;

    /**
     * 所属部门（用于演示 Feign 的查询参数传递）。
     */
    private String department;

    /**
     * 创建时间。
     */
    private LocalDateTime createTime;

    public UserDTO() {
    }

    public UserDTO(Long id, String username, String nickname, String email, String department) {
        this.id = id;
        this.username = username;
        this.nickname = nickname;
        this.email = email;
        this.department = department;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    @Override
    public String toString() {
        return "UserDTO{id=" + id + ", username='" + username + "', nickname='" + nickname
                + "', email='" + email + "', department='" + department + "'}";
    }
}
