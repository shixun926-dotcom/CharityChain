package com.charitychain.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.constant.UserRole;
import com.charitychain.common.exception.BizException;
import com.charitychain.user.dto.ResetPasswordReq;
import com.charitychain.user.dto.SysUserCreateReq;
import com.charitychain.user.dto.SysUserQuery;
import com.charitychain.user.dto.SysUserVO;
import com.charitychain.user.dto.UserRoleReq;
import com.charitychain.user.dto.UserStatusReq;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 系统账号治理（API-07~11）。
 *
 * <p>所有写操作都在 Service 入口做三道边界校验，顺序固定、不可缺省：</p>
 * <ol>
 *   <li><b>目标存在</b>：查不到按 ERR-20007 返回，不用「操作成功」掩盖错误；</li>
 *   <li><b>不可操作自身</b>：禁用/降级/重置自己会造成「把自己锁在门外」或提权逃逸，一律拒绝；</li>
 *   <li><b>末位管理员保护</b>：禁用或降级方向涉及 SYS_ADMIN 时，先数启用中的管理员，
 *       仅剩最后一个则拒绝，避免系统进入无人可治理的死锁状态。</li>
 * </ol>
 *
 * <p>账号禁用后无需额外令牌黑名单：JWT 过滤器每请求查库校验 status（文档 2.4），
 * 未过期令牌在下一次请求即失效。</p>
 */
@Service
public class SysUserService {

    private final SysUserMapper userMapper;

    private final PasswordEncoder passwordEncoder;

    public SysUserService(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    // ------------------------------------------------------------------
    // API-07 用户列表
    // ------------------------------------------------------------------

    public PageResult<SysUserVO> list(SysUserQuery query) {
        // 角色筛选走白名单：非法角色在入口拒绝，不让它退化成「查不到」的静默结果
        String roleCode = normalizeRoleFilter(query.roleCode());
        String keyword = query.keyword() == null || query.keyword().isBlank()
                ? null : query.keyword().trim();

        String status = query.status();
        boolean hasStatus = status != null && !status.isBlank();
        // 注意：eq(condition, column, value) 的 value 会被立即求值，即使 condition=false。
        // 所以这里必须先判空再转换，不能在 value 位置直接写 Integer.valueOf(status)，
        // 否则 status 缺省时抛 NumberFormatException → 500（真实联调抓到的边界 bug）。
        Integer statusValue = hasStatus ? Integer.valueOf(status) : null;
        IPage<SysUser> page = userMapper.selectPage(
                new Page<>(query.pageOr(1), query.sizeOr(10)),
                Wrappers.<SysUser>lambdaQuery()
                        .eq(roleCode != null, SysUser::getRoleCode, roleCode)
                        .eq(hasStatus, SysUser::getStatus, statusValue)
                        // 关键词三字段取并集后作为一个整体分组，避免 or 脱离 role/status 过滤
                        .and(keyword != null, w -> w.like(SysUser::getUsername, keyword)
                                .or().like(SysUser::getNickname, keyword)
                                .or().like(SysUser::getOrgName, keyword))
                        .orderByDesc(SysUser::getId));
        return PageResult.of(page.getRecords().stream().map(SysUserVO::of).toList(),
                (int) page.getCurrent(), (int) page.getSize(), page.getTotal());
    }

    /** 空角色表示不过滤；非空必须是合法角色，防止筛选参数成为绕过入口。 */
    private String normalizeRoleFilter(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return null;
        }
        return UserRole.from(roleCode).name();
    }

    // ------------------------------------------------------------------
    // API-08 创建组织账号
    // ------------------------------------------------------------------

    @Transactional
    public SysUserVO createOrg(SysUserCreateReq req) {
        String username = req.username().trim();
        Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.USERNAME_EXISTS);
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname().trim());
        user.setEmail(req.email());
        user.setRoleCode(UserRole.ORG.name()); // 角色写死，请求体根本没有 roleCode 字段
        user.setOrgName(req.orgName().trim());
        user.setOrgLicense(req.orgLicense());
        user.setOrgIntro(req.orgIntro());
        user.setStatus(1);
        user.setLoginFailCnt(0);
        userMapper.insert(user);
        return SysUserVO.of(user);
    }

    // ------------------------------------------------------------------
    // API-09 启用/禁用
    // ------------------------------------------------------------------

    @Transactional
    public SysUserVO changeStatus(Long operatorId, Long targetId, UserStatusReq req) {
        SysUser target = requireTarget(targetId);
        requireNotSelf(operatorId, target, "禁用/启用");

        if (!req.enabled() && UserRole.SYS_ADMIN.name().equals(target.getRoleCode())) {
            // 仅当目标当前处于启用态时才会减少管理员总数；已禁用者再禁用不改变计数
            if (target.getStatus() != null && target.getStatus() == 1) {
                protectLastAdmin(target.getRoleCode(), "禁用");
            }
        }
        SysUser update = new SysUser();
        update.setId(targetId);
        update.setStatus(req.enabled() ? 1 : 0);
        if (req.enabled()) {
            // 启用时清除遗留的失败计数与锁定，否则账号可能「启用但仍锁定」
            update.setLoginFailCnt(0);
            update.setLockedUntil(null);
        }
        userMapper.updateById(update);
        return SysUserVO.of(userMapper.selectById(targetId));
    }

    // ------------------------------------------------------------------
    // API-10 调整角色
    // ------------------------------------------------------------------

    @Transactional
    public SysUserVO changeRole(Long operatorId, Long targetId, UserRoleReq req) {
        SysUser target = requireTarget(targetId);
        requireNotSelf(operatorId, target, "调整角色");
        UserRole next = UserRole.from(req.roleCode());

        boolean leavingAdmin = UserRole.SYS_ADMIN.name().equals(target.getRoleCode())
                && next != UserRole.SYS_ADMIN
                && target.getStatus() != null && target.getStatus() == 1;
        if (leavingAdmin) {
            protectLastAdmin(target.getRoleCode(), "降级");
        }
        SysUser update = new SysUser();
        update.setId(targetId);
        update.setRoleCode(next.name());
        userMapper.updateById(update);
        return SysUserVO.of(userMapper.selectById(targetId));
    }

    // ------------------------------------------------------------------
    // API-11 重置密码
    // ------------------------------------------------------------------

    @Transactional
    public void resetPassword(Long operatorId, Long targetId, ResetPasswordReq req) {
        SysUser target = requireTarget(targetId);
        requireNotSelf(operatorId, target, "重置密码");

        SysUser update = new SysUser();
        update.setId(targetId);
        update.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        // 密码重置是账号恢复手段：必须同时解锁并清零失败计数，
        // 否则管理员改完密码，用户仍因遗留锁定无法登录，演示时会以为接口坏了
        update.setLoginFailCnt(0);
        update.setLockedUntil(null);
        userMapper.updateById(update);
    }

    // ------------------------------------------------------------------
    // 共用边界
    // ------------------------------------------------------------------

    private SysUser requireTarget(Long targetId) {
        if (targetId == null || targetId <= 0) {
            throw BizException.param("id", "用户 id 不合法");
        }
        SysUser target = userMapper.selectById(targetId);
        if (target == null) {
            throw new BizException(ErrorCode.USER_NOT_FOUND);
        }
        return target;
    }

    /** 文档 F-UM-07：不允许管理员修改自己的角色；同理也不允许禁用/重置自己。 */
    private void requireNotSelf(Long operatorId, SysUser target, String action) {
        if (operatorId != null && operatorId.equals(target.getId())) {
            throw new BizException(ErrorCode.SELF_OPERATION_DENIED, "不能" + action + "自己");
        }
    }

    /** 末位 SYS_ADMIN 保护：启用中的管理员仅剩 1 个时，禁止再减少。 */
    private void protectLastAdmin(String roleCode, String action) {
        long active = userMapper.countActiveByRole(roleCode);
        if (active <= 1) {
            throw new BizException(ErrorCode.LAST_ADMIN_DENIED,
                    "系统至少需要保留一名启用的管理员，无法" + action + "最后一名系统管理员");
        }
    }
}
