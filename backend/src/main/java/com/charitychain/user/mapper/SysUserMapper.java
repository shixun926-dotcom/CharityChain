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
}
