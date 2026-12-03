package com.charitychain.chain.dto;

import com.charitychain.chain.entity.BlockchainTransaction;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 链上交易视图（API-60 列表 / API-61 详情）。
 *
 * <p>阶段二 Mock 网关下 gas/nonce 为空属正常；阶段三 Web3j 网关回执会回填。</p>
 */
public record ChainTxVO(
        String txHash,
        String bizType,
        String bizNo,
        String recordKey,
        String method,
        String status,
        Long blockNumber,
        Long gasUsed,
        Long gasPrice,
        String contractAddress,
        String fromAddress,
        String revertReason,
        String recordedAt
) {

    public static ChainTxVO of(BlockchainTransaction tx) {
        return new ChainTxVO(
                tx.getTxHash(), tx.getBizType(), tx.getBizNo(), tx.getRecordKey(),
                tx.getMethod(), tx.getStatus(), tx.getBlockNumber(), tx.getGasUsed(),
                tx.getGasPrice(), tx.getContractAddress(), tx.getFromAddress(),
                tx.getRevertReason(), iso(tx.getConfirmedAt()));
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"));
    }
}
