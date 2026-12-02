package com.charitychain.common.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 单号序列取号 Mapper（sys_sequence 表，v2.2 新增）。
 *
 * <p>取号两步必须在<b>同一事务、同一连接</b>内执行
 * （{@code DbBizNoSequenceProvider} 用 REQUIRES_NEW 保证）：</p>
 * <ol>
 *   <li>{@link #advance}：upsert 自增序号，并借 {@code LAST_INSERT_ID(id)}
 *       把行 id 带回当前连接（锁载体）；</li>
 *   <li>{@link #selectSeq}：读回当前序号。</li>
 * </ol>
 *
 * <p><b>为什么不直接读 LAST_INSERT_ID() 当序号</b>：首次插入走 INSERT VALUES 分支，
 * MySQL 不会把业务序号写入 LAST_INSERT_ID，池化连接上会读到其他表残留的自增值甚至 0，
 * 表现为间歇性「当日单号已用尽」。见 schema.sql 第 11 节注释。</p>
 */
public interface SysSequenceMapper {

    /**
     * 取号第一步：首插（seq=1）或自增（seq+1），并把行 id 写入 LAST_INSERT_ID。
     * ON DUPLICATE KEY UPDATE 对同一行加排他锁，并发取号天然串行化。
     */
    @Insert("""
            INSERT INTO sys_sequence (scope) VALUES (#{scope})
            ON DUPLICATE KEY UPDATE seq = seq + 1, id = LAST_INSERT_ID(id)
            """)
    int advance(@Param("scope") String scope);

    /** 取号第二步：读回当前序号（同事务内读到的是本连接刚更新的值）。 */
    @Select("SELECT seq FROM sys_sequence WHERE scope = #{scope}")
    long selectSeq(@Param("scope") String scope);
}
