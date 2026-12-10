package com.charitychain.chain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.chain.entity.ChainTask;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 上链任务 Mapper。全部状态流转都用<b>条件更新</b>返回受影响行数，
 * 多实例并发下天然互斥（乐观抢占，文档 4.5.3）。
 */
public interface ChainTaskMapper extends BaseMapper<ChainTask> {

    /** 可投递的任务：PENDING/RETRY_WAIT 且到期，按创建顺序投递。 */
    @Select("""
            SELECT * FROM chain_task
             WHERE status IN ('PENDING', 'RETRY_WAIT') AND next_retry_at <= NOW(3)
             ORDER BY id ASC LIMIT #{limit}
            """)
    List<ChainTask> selectDispatchable(@Param("limit") int limit);

    /** 乐观抢占：仅当仍处于可投递状态时置为 SENDING，抢不到说明别的线程已处理。 */
    @Update("""
            UPDATE chain_task SET status = 'SENDING'
             WHERE id = #{id} AND status IN ('PENDING', 'RETRY_WAIT')
            """)
    int markSending(@Param("id") Long id);

    /** 失败退避：记录失败原因，到 next_retry_at 再试。 */
    @Update("""
            UPDATE chain_task SET status = 'RETRY_WAIT', retry_count = #{retryCount},
                   next_retry_at = #{nextRetryAt}, last_error = #{error}
             WHERE id = #{id}
            """)
    int retryLater(@Param("id") Long id, @Param("retryCount") int retryCount,
                   @Param("nextRetryAt") LocalDateTime nextRetryAt, @Param("error") String error);

    /** 终态：成功。 */
    @Update("UPDATE chain_task SET status = 'SUCCESS', last_tx_hash = #{txHash} WHERE id = #{id}")
    int finishSuccess(@Param("id") Long id, @Param("txHash") String txHash);

    /** 终态：重试耗尽，等待人工重推。 */
    @Update("UPDATE chain_task SET status = 'DEAD', last_error = #{error} WHERE id = #{id}")
    int finishDead(@Param("id") Long id, @Param("error") String error);

    /**
     * SENDING 超时回收（文档 4.5.6）：进程在 SENDING 期间崩溃会让任务永久卡死，
     * 必须把超过阈值未更新的任务重置回 RETRY_WAIT。
     */
    @Update("""
            UPDATE chain_task SET status = 'RETRY_WAIT', last_error = 'SENDING 超时回收'
             WHERE status = 'SENDING' AND updated_at < NOW(3) - INTERVAL #{timeoutSeconds} SECOND
            """)
    int recycleStaleSending(@Param("timeoutSeconds") int timeoutSeconds);

    /** 管理员手动重推：DEAD → PENDING（API-66）。 */
    @Update("""
            UPDATE chain_task SET status = 'PENDING', next_retry_at = NOW(3), retry_count = 0
             WHERE id = #{id} AND status = 'DEAD'
            """)
    int requeue(@Param("id") Long id);

    /** 按任务号查询（API-66 人工重推）。 */
    @Select("SELECT * FROM chain_task WHERE task_no = #{taskNo}")
    ChainTask selectByTaskNo(@Param("taskNo") String taskNo);

    /** 验证侧：按业务类型 + 单号取成功任务，其 payload 即链上存证快照。 */
    @Select("""
            SELECT * FROM chain_task
             WHERE biz_type = #{bizType} AND biz_no = #{bizNo} AND status = 'SUCCESS'
             ORDER BY id DESC LIMIT 1
            """)
    ChainTask selectSuccessByBiz(@Param("bizType") String bizType, @Param("bizNo") String bizNo);

    /**
     * 清理长期滞留的失败任务（F-SY-04 每日）。
     *
     * <p>只删 DEAD 且超过保留期的任务：SUCCESS 是上链审计痕迹，不能动；
     * DEAD 的 payload 与 last_error 已在日志里留过，且管理员长时间未重推，才允许清。</p>
     */
    @Delete("DELETE FROM chain_task WHERE status = 'DEAD' AND updated_at < #{before}")
    int deleteDeadBefore(@Param("before") LocalDateTime before);

    /** 各状态任务数（API-67 链上健康度）。 */
    @Select("SELECT status, COUNT(*) AS cnt FROM chain_task GROUP BY status")
    java.util.List<StatusCount> countGroupByStatus();

    /** 状态计数投影（MyBatis 按列名映射）。 */
    class StatusCount {
        private String status;
        private long cnt;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public long getCnt() {
            return cnt;
        }

        public void setCnt(long cnt) {
            this.cnt = cnt;
        }
    }
}
