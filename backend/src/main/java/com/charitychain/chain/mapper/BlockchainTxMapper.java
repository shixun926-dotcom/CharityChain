package com.charitychain.chain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.chain.entity.BlockchainTransaction;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 链上交易台账 Mapper。所有查询只读——链上记录一旦写入不可修改（文档 5.2）。
 */
public interface BlockchainTxMapper extends BaseMapper<BlockchainTransaction> {

    /** 按交易哈希查询（API-61）。 */
    @Select("SELECT * FROM blockchain_transaction WHERE tx_hash = #{txHash}")
    BlockchainTransaction selectByTxHash(@Param("txHash") String txHash);

    /** 验证侧：按业务类型 + 单号取成功交易，得到链上确认时间与交易哈希。 */
    @Select("""
            SELECT * FROM blockchain_transaction
             WHERE biz_type = #{bizType} AND biz_no = #{bizNo} AND status = 'SUCCESS'
             ORDER BY id DESC LIMIT 1
            """)
    BlockchainTransaction selectSuccessByBiz(@Param("bizType") String bizType, @Param("bizNo") String bizNo);

    /** 链上交易分页（API-60）：可选按业务类型 / 状态过滤。 */
    @Select("""
            <script>
            SELECT * FROM blockchain_transaction
            <where>
              <if test="bizType != null and bizType != ''"> AND biz_type = #{bizType} </if>
              <if test="status != null and status != ''"> AND status = #{status} </if>
            </where>
            ORDER BY confirmed_at DESC, id DESC
            </script>
            """)
    Page<BlockchainTransaction> selectPage(Page<BlockchainTransaction> page,
                                           @Param("bizType") String bizType,
                                           @Param("status") String status);

    /** 成功交易总数（API-70 平台概览的 chainRecordCount）。 */
    @Select("SELECT COUNT(*) FROM blockchain_transaction WHERE status = 'SUCCESS'")
    long countSuccess();
}
