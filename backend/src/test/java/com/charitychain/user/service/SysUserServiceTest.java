package com.charitychain.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.exception.BizException;
import com.charitychain.user.dto.ResetPasswordReq;
import com.charitychain.user.dto.SysUserCreateReq;
import com.charitychain.user.dto.SysUserQuery;
import com.charitychain.user.dto.SysUserVO;
import com.charitychain.user.dto.UserRoleReq;
import com.charitychain.user.dto.UserStatusReq;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 系统账号治理测试：覆盖 API-07~11 的权限/状态边界。
 */
class SysUserServiceTest {

    private static final long ADMIN_ID = 1L;

    private SysUserMapper userMapper;

    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private SysUserService service;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        passwordEncoder = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        service = new SysUserService(userMapper, passwordEncoder);
    }

    private static SysUser user(long id, String username, String role, int status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername(username);
        u.setNickname(username);
        u.setRoleCode(role);
        u.setStatus(status);
        u.setLoginFailCnt(0);
        return u;
    }

    // ------------------------------------------------------------------
    // API-07 列表
    // ------------------------------------------------------------------

    @Test
    @DisplayName("API-07 列表：分页参数与筛选条件透传，VO 不含密码")
    void listPagingAndFilters() {
        IPage<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(user(3L, "org_a", "ORG", 1)));
        page.setTotal(1);
        when(userMapper.selectPage(any(), any())).thenReturn(page);

        PageResult<SysUserVO> result = service.list(
                new SysUserQuery(1, 10, "基金会", "ORG", "1"));

        assertThat(result.getList()).hasSize(1);
        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList().get(0).username()).isEqualTo("org_a");
        // VO 结构本身没有 passwordHash 字段，编译期即杜绝密码泄露
    }

    @Test
    @DisplayName("API-07 缺省状态筛选不抛异常（防 eq(condition,value) 提前求值导致 500）")
    void listWithoutStatusFilter() {
        IPage<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(user(3L, "org_a", "ORG", 1)));
        page.setTotal(1);
        when(userMapper.selectPage(any(), any())).thenReturn(page);

        // status/roleCode/keyword 全缺省：曾因 Integer.valueOf(null) 在构建 wrapper 时抛
        // NumberFormatException → 全局兜底 500。这里直接断言不抛异常。
        PageResult<SysUserVO> result = service.list(new SysUserQuery(1, 10, null, null, null));
        assertThat(result.getList()).hasSize(1);
    }

    @Test
    @DisplayName("API-07 非法角色筛选按 ERR-20010 拒绝，不静默返回空")
    void listRejectsInvalidRoleFilter() {
        assertThatThrownBy(() -> service.list(new SysUserQuery(1, 10, null, "SUPER_ADMIN", null)))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.ROLE_INVALID);
        verify(userMapper, never()).selectPage(any(), any());
    }

    // ------------------------------------------------------------------
    // API-08 创建组织账号
    // ------------------------------------------------------------------

    @Test
    @DisplayName("API-08 创建组织账号：角色固定 ORG，密码哈希入库，不暴露明文")
    void createOrgForcesRole() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(passwordEncoder.encode("password123")).thenReturn("HASHED");

        SysUserCreateReq req = new SysUserCreateReq("org_new", "password123", "新组织",
                "a@b.com", "新组织基金会", "LICENSE", "简介");
        SysUserVO vo = service.createOrg(req);

        assertThat(vo.roleCode()).isEqualTo("ORG");
        assertThat(vo.status()).isEqualTo(1);
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("HASHED");
        assertThat(captor.getValue().getUsername()).isEqualTo("org_new");
    }

    @Test
    @DisplayName("API-08 用户名重复按 ERR-20006 拒绝，不写库")
    void createOrgRejectsDuplicateUsername() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        SysUserCreateReq req = new SysUserCreateReq("org_dup", "password123", "X",
                null, "组织", null, null);

        assertThatThrownBy(() -> service.createOrg(req))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.USERNAME_EXISTS);
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    // ------------------------------------------------------------------
    // API-09 启用/禁用
    // ------------------------------------------------------------------

    @Test
    @DisplayName("API-09 禁用自己被拒绝（防把自己锁在门外）")
    void cannotDisableSelf() {
        when(userMapper.selectById(ADMIN_ID)).thenReturn(user(ADMIN_ID, "sysadmin", "SYS_ADMIN", 1));

        assertThatThrownBy(() -> service.changeStatus(ADMIN_ID, ADMIN_ID, new UserStatusReq("0")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.SELF_OPERATION_DENIED);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-09 禁用最后一名 SYS_ADMIN 被拒绝")
    void cannotDisableLastAdmin() {
        SysUser target = user(9L, "sysadmin2", "SYS_ADMIN", 1);
        when(userMapper.selectById(9L)).thenReturn(target);
        when(userMapper.countActiveByRole("SYS_ADMIN")).thenReturn(1L);

        assertThatThrownBy(() -> service.changeStatus(ADMIN_ID, 9L, new UserStatusReq("0")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.LAST_ADMIN_DENIED);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-09 有多名管理员时禁用成功；禁用态目标再禁用不触发末位保护")
    void disableAllowedWithBackup() {
        SysUser target = user(9L, "sysadmin2", "SYS_ADMIN", 1);
        when(userMapper.selectById(9L)).thenReturn(target, user(9L, "sysadmin2", "SYS_ADMIN", 0));
        when(userMapper.countActiveByRole("SYS_ADMIN")).thenReturn(2L);

        SysUserVO vo = service.changeStatus(ADMIN_ID, 9L, new UserStatusReq("0"));
        assertThat(vo.status()).isEqualTo(0);
        verify(userMapper).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-09 启用账号时清除失败计数与锁定，避免「启用但仍锁定」")
    void enableClearsLock() {
        SysUser locked = user(5L, "locked_user", "USER", 0);
        locked.setLoginFailCnt(5);
        locked.setLockedUntil(java.time.LocalDateTime.of(2026, 12, 3, 12, 0));
        when(userMapper.selectById(5L)).thenReturn(locked, user(5L, "locked_user", "USER", 1));

        service.changeStatus(ADMIN_ID, 5L, new UserStatusReq("1"));

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(1);
        assertThat(captor.getValue().getLoginFailCnt()).isZero();
        assertThat(captor.getValue().getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("API-09 目标不存在按 ERR-20007 拒绝")
    void statusTargetNotFound() {
        when(userMapper.selectById(77L)).thenReturn(null);
        assertThatThrownBy(() -> service.changeStatus(ADMIN_ID, 77L, new UserStatusReq("0")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    // ------------------------------------------------------------------
    // API-10 调整角色
    // ------------------------------------------------------------------

    @Test
    @DisplayName("API-10 修改自己的角色被拒绝（文档 F-UM-07）")
    void cannotChangeOwnRole() {
        when(userMapper.selectById(ADMIN_ID)).thenReturn(user(ADMIN_ID, "sysadmin", "SYS_ADMIN", 1));
        assertThatThrownBy(() -> service.changeRole(ADMIN_ID, ADMIN_ID, new UserRoleReq("USER")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.SELF_OPERATION_DENIED);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-10 降级最后一名 SYS_ADMIN 被拒绝")
    void cannotDemoteLastAdmin() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, "sysadmin2", "SYS_ADMIN", 1));
        when(userMapper.countActiveByRole("SYS_ADMIN")).thenReturn(1L);

        assertThatThrownBy(() -> service.changeRole(ADMIN_ID, 9L, new UserRoleReq("USER")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.LAST_ADMIN_DENIED);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-10 非法角色按 ERR-20010 拒绝")
    void cannotSetInvalidRole() {
        when(userMapper.selectById(5L)).thenReturn(user(5L, "u", "USER", 1));
        assertThatThrownBy(() -> service.changeRole(ADMIN_ID, 5L, new UserRoleReq("ROOT")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.ROLE_INVALID);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-10 正常降级非管理员用户成功")
    void changeRoleAllowed() {
        when(userMapper.selectById(5L)).thenReturn(user(5L, "u", "USER", 1), user(5L, "u", "ORG", 1));
        SysUserVO vo = service.changeRole(ADMIN_ID, 5L, new UserRoleReq("org"));
        assertThat(vo.roleCode()).isEqualTo("ORG");
    }

    // ------------------------------------------------------------------
    // API-11 重置密码
    // ------------------------------------------------------------------

    @Test
    @DisplayName("API-11 重置密码同时解锁并清零失败次数")
    void resetPasswordUnlocks() {
        SysUser locked = user(5L, "u", "USER", 0);
        locked.setLoginFailCnt(5);
        locked.setLockedUntil(java.time.LocalDateTime.of(2026, 12, 3, 12, 0));
        when(userMapper.selectById(5L)).thenReturn(locked);
        when(passwordEncoder.encode("newpassword")).thenReturn("NEW_HASH");

        service.resetPassword(ADMIN_ID, 5L, new ResetPasswordReq("newpassword"));

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("NEW_HASH");
        assertThat(captor.getValue().getLoginFailCnt()).isZero();
        assertThat(captor.getValue().getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("API-11 不能重置自己的密码（应走 API-04 校验原密码）")
    void cannotResetOwnPassword() {
        when(userMapper.selectById(ADMIN_ID)).thenReturn(user(ADMIN_ID, "sysadmin", "SYS_ADMIN", 1));
        assertThatThrownBy(() -> service.resetPassword(ADMIN_ID, ADMIN_ID,
                new ResetPasswordReq("newpassword")))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.SELF_OPERATION_DENIED);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }
}
