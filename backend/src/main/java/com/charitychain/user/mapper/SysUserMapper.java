package com.charitychain.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.user.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 用户 Mapper。基础 CRUD 继承 BaseMapper，这里只补充管理端所需的统计查询。
 */
public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * 统计「启用中」的指定角色用户数（末位系统管理员保护用）。
     *
     * <p>只数 status=1 的逻辑未删除用户。禁用与降级共用此方法，
     * 确保不会因最后一名管理员的操作把系统锁死。</p>
     */
    @Select("SELECT COUNT(*) FROM sys_user WHERE role_code = #{roleCode} "
            + "AND status = 1 AND deleted = 0")
    long countActiveByRole(@Param("roleCode") String roleCode);

    /**
     * 锁定一个用户行（{@code SELECT ... FOR UPDATE}），用于把同一组织的并发操作串行化。
     *
     * <p>当前用途是 BIZ-04「同组织最多 5 个待审项目」：只做 COUNT 校验挡不住并发——
     * 两个请求可能同时读到 4 而都放行。先锁组织账号行再计数，第二个请求会等第一个提交后再读，
     * 才能保证上限不被突破。必须在事务内调用，否则锁立即释放、等于没加。</p>
     *
     * @param id 用户 id
     * @return 存在则返回 id，不存在返回 null
     */
    @Select("SELECT id FROM sys_user WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Long lockById(@Param("id") Long id);
}
