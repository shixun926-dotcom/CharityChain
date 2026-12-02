package com.charitychain.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 用户（含公益组织账号），对应 {@code sys_user} 表。
 *
 * <p>字段与 6.4 DDL 一致；{@code created_at/updated_at} 由数据库维护，
 * 实体不映射写入。{@code deleted} 走 MyBatis-Plus 逻辑删除。</p>
 */
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** BCrypt 哈希。任何接口不得把它序列化出去。 */
    private String passwordHash;

    private String nickname;

    private String email;

    /** USER/ORG/PLATFORM_ADMIN/SYS_ADMIN，MVP 单角色（文档 2.1）。 */
    private String roleCode;

    private String orgName;

    private String orgLicense;

    private String orgIntro;

    /** 1 正常 0 禁用。每次请求都会校验（文档 2.4）。 */
    private Integer status;

    /** 连续登录失败次数，成功登录后清零。 */
    private Integer loginFailCnt;

    /** 锁定截止时间（连续 5 次失败锁 15 分钟）。 */
    private LocalDateTime lockedUntil;

    private LocalDateTime lastLoginAt;

    @TableLogic
    private Integer deleted;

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

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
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

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getOrgName() {
        return orgName;
    }

    public void setOrgName(String orgName) {
        this.orgName = orgName;
    }

    public String getOrgLicense() {
        return orgLicense;
    }

    public void setOrgLicense(String orgLicense) {
        this.orgLicense = orgLicense;
    }

    public String getOrgIntro() {
        return orgIntro;
    }

    public void setOrgIntro(String orgIntro) {
        this.orgIntro = orgIntro;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getLoginFailCnt() {
        return loginFailCnt;
    }

    public void setLoginFailCnt(Integer loginFailCnt) {
        this.loginFailCnt = loginFailCnt;
    }

    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(LocalDateTime lockedUntil) {
        this.lockedUntil = lockedUntil;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }
}
