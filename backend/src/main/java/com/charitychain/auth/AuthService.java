package com.charitychain.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.charitychain.auth.dto.ChangePasswordReq;
import com.charitychain.auth.dto.LoginReq;
import com.charitychain.auth.dto.LoginVO;
import com.charitychain.auth.dto.RegisterReq;
import com.charitychain.auth.dto.UserVO;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysRoleMapper;
import com.charitychain.user.mapper.SysUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 认证服务（API-01~04）。
 *
 * <p>安全设计点（文档 2.4 / 10.1）：</p>
 * <ul>
 *   <li>登录失败统一 ERR-20001，不区分「用户不存在」与「密码错误」，防账号枚举；</li>
 *   <li>连续 5 次失败锁定 15 分钟（{@code login_fail_cnt/locked_until}，按 UTC 计）；</li>
 *   <li>只有 USER 角色可自注册；组织与管理员账号由系统管理员开通（文档 2.1）。</li>
 * </ul>
 */
@Service
public class AuthService implements JwtAuthenticationFilter.UserStatusChecker {

    /** 连续失败次数达到该值即锁定。 */
    public static final int MAX_LOGIN_FAIL = 5;

    /** 锁定时长（分钟）。 */
    public static final int LOCK_MINUTES = 15;

    private static final String DEFAULT_ROLE = "USER";

    private final SysUserMapper userMapper;

    private final SysRoleMapper roleMapper;

    private final PasswordEncoder passwordEncoder;

    private final JwtTokenProvider tokenProvider;

    private final Clock clock;

    public AuthService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                       PasswordEncoder passwordEncoder, JwtTokenProvider tokenProvider, Clock clock) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.clock = clock;
    }

    /** 当前 UTC 时间。数据库存 UTC（文档 0.2），会话时区已由 JDBC 固定为 UTC。 */
    static LocalDateTime nowUtc(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    // ------------------------------------------------------------------
    // API-01 注册
    // ------------------------------------------------------------------

    @Transactional
    public UserVO register(RegisterReq req) {
        Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, req.username()));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.USERNAME_EXISTS);
        }
        SysUser user = new SysUser();
        user.setUsername(req.username());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname() == null || req.nickname().isBlank()
                ? req.username() : req.nickname().trim());
        user.setEmail(req.email());
        user.setRoleCode(DEFAULT_ROLE);
        user.setStatus(1);
        user.setLoginFailCnt(0);
        userMapper.insert(user);
        return UserVO.of(user, roleMapper.selectPermissions(DEFAULT_ROLE));
    }

    // ------------------------------------------------------------------
    // API-02 登录
    // ------------------------------------------------------------------

    @Transactional
    public LoginVO login(LoginReq req) {
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, req.username().trim()));
        if (user == null) {
            // 与「密码错误」返回完全一致的错误，防止用户名探测
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }
        LocalDateTime now = nowUtc(clock);
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new BizException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            recordLoginFailure(user, now);
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }
        // 成功：清零失败计数，刷新最近登录时间
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLoginFailCnt(0);
        update.setLockedUntil(null);
        update.setLastLoginAt(now);
        userMapper.updateById(update);

        LoginUser principal = new LoginUser(user.getId(), user.getUsername(),
                user.getNickname(), user.getRoleCode());
        return new LoginVO(tokenProvider.create(principal), "Bearer",
                tokenProvider.expireSeconds(), UserVO.of(user, roleMapper.selectPermissions(user.getRoleCode())));
    }

    private void recordLoginFailure(SysUser user, LocalDateTime now) {
        int nextFail = (user.getLoginFailCnt() == null ? 0 : user.getLoginFailCnt()) + 1;
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLoginFailCnt(nextFail);
        if (nextFail >= MAX_LOGIN_FAIL) {
            update.setLockedUntil(now.plusMinutes(LOCK_MINUTES));
        }
        userMapper.updateById(update);
    }

    // ------------------------------------------------------------------
    // API-03 当前用户
    // ------------------------------------------------------------------

    public UserVO me(LoginUser principal) {
        SysUser user = requireUser(principal.userId());
        return UserVO.of(user, roleMapper.selectPermissions(user.getRoleCode()));
    }

    // ------------------------------------------------------------------
    // API-04 修改密码
    // ------------------------------------------------------------------

    @Transactional
    public void changePassword(LoginUser principal, ChangePasswordReq req) {
        SysUser user = requireUser(principal.userId());
        if (!passwordEncoder.matches(req.oldPassword(), user.getPasswordHash())) {
            throw BizException.param("oldPassword", "原密码不正确");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw BizException.param("newPassword", "新密码不能与原密码相同");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userMapper.updateById(update);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    // ------------------------------------------------------------------
    // JwtAuthenticationFilter.UserStatusChecker
    // ------------------------------------------------------------------

    /**
     * 每次请求校验账号状态（文档 2.4）：管理员禁用账号后，未过期的 token 立即失效。
     */
    @Override
    public LoginUser loadActive(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            return null;
        }
        return new LoginUser(user.getId(), user.getUsername(), user.getNickname(), user.getRoleCode());
    }
}
