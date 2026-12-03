package com.charitychain.user.service;

import com.charitychain.auth.dto.UserVO;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.constant.UserRole;
import com.charitychain.common.exception.BizException;
import com.charitychain.user.dto.ProfileUpdateReq;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysRoleMapper;
import com.charitychain.user.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API-05 修改个人资料。
 *
 * <p>设计要点：只接受「本人可改」字段（昵称/邮箱/组织信息），任何提权相关字段
 * （角色/状态/用户名/密码）都不在本接口的入参里——职责分离比事后过滤更安全。</p>
 */
@Service
public class UserProfileService {

    private final SysUserMapper userMapper;

    private final SysRoleMapper roleMapper;

    public UserProfileService(SysUserMapper userMapper, SysRoleMapper roleMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    @Transactional
    public UserVO update(LoginUser principal, ProfileUpdateReq req) {
        SysUser current = userMapper.selectById(principal.userId());
        if (current == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        // 组织信息仅 ORG 角色可改；非组织用户即使构造请求也拒绝，静默忽略会掩盖攻击尝试
        boolean orgFieldsPresent = req.orgName() != null || req.orgLicense() != null || req.orgIntro() != null;
        if (orgFieldsPresent && !UserRole.ORG.name().equals(current.getRoleCode())) {
            throw BizException.param("orgName", "只有组织账号可以修改组织信息");
        }
        // 空用户名/角色变更请求体没有实际更新，直接返回当前视图（幂等，不报错）
        SysUser update = new SysUser();
        update.setId(current.getId());
        update.setNickname(req.nickname());
        update.setEmail(req.email());
        update.setOrgName(req.orgName());
        update.setOrgLicense(req.orgLicense());
        update.setOrgIntro(req.orgIntro());
        if (req.nickname() != null || req.email() != null || orgFieldsPresent) {
            userMapper.updateById(update);
            current = userMapper.selectById(current.getId());
        }
        return UserVO.of(current, roleMapper.selectPermissions(current.getRoleCode()));
    }
}
