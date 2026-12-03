package com.charitychain.user.service;

import com.charitychain.auth.LoginUser;
import com.charitychain.auth.dto.UserVO;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import com.charitychain.user.dto.ProfileUpdateReq;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysRoleMapper;
import com.charitychain.user.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * API-05 个人资料修改测试：字段白名单与组织字段权限边界。
 */
class UserProfileServiceTest {

    private static final long USER_ID = 5L;

    private SysUserMapper userMapper;

    private SysRoleMapper roleMapper;

    private UserProfileService service;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        roleMapper = mock(SysRoleMapper.class);
        service = new UserProfileService(userMapper, roleMapper);
        when(roleMapper.selectPermissions(any())).thenReturn(List.of("project:read"));
    }

    private static SysUser user(String role) {
        SysUser u = new SysUser();
        u.setId(USER_ID);
        u.setUsername("u");
        u.setNickname("old");
        u.setEmail("old@x.com");
        u.setRoleCode(role);
        u.setStatus(1);
        return u;
    }

    private static final LoginUser PRINCIPAL = new LoginUser(USER_ID, "u", "old", "USER");

    @Test
    @DisplayName("API-05 普通用户修改昵称/邮箱成功")
    void updateBasicFields() {
        when(userMapper.selectById(USER_ID)).thenReturn(user("USER"), user("USER"));
        ProfileUpdateReq req = new ProfileUpdateReq("new", "new@x.com", null, null, null);

        UserVO vo = service.update(PRINCIPAL, req);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNickname()).isEqualTo("new");
        assertThat(captor.getValue().getEmail()).isEqualTo("new@x.com");
        assertThat(vo).isNotNull();
    }

    @Test
    @DisplayName("API-05 非组织用户提交组织字段被拒绝（防越权改组织信息）")
    void nonOrgCannotChangeOrgFields() {
        when(userMapper.selectById(USER_ID)).thenReturn(user("USER"));
        ProfileUpdateReq req = new ProfileUpdateReq(null, null, "假基金会", null, null);

        assertThatThrownBy(() -> service.update(PRINCIPAL, req))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    @DisplayName("API-05 组织用户可修改组织信息")
    void orgCanChangeOrgFields() {
        when(userMapper.selectById(USER_ID)).thenReturn(user("ORG"), user("ORG"));
        LoginUser orgPrincipal = new LoginUser(USER_ID, "u", "old", "ORG");
        ProfileUpdateReq req = new ProfileUpdateReq(null, null, "真基金会", "LICENSE", "简介");

        service.update(orgPrincipal, req);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getOrgName()).isEqualTo("真基金会");
        assertThat(captor.getValue().getOrgLicense()).isEqualTo("LICENSE");
    }

    @Test
    @DisplayName("API-05 空请求体不触发写库（幂等）")
    void emptyRequestNoWrite() {
        when(userMapper.selectById(USER_ID)).thenReturn(user("USER"));
        ProfileUpdateReq req = new ProfileUpdateReq(null, null, null, null, null);

        service.update(PRINCIPAL, req);

        verify(userMapper, never()).updateById(any(SysUser.class));
    }
}
