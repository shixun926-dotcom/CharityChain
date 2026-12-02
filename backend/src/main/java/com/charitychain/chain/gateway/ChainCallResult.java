package com.charitychain.chain.gateway;

/**
 * 链上回执。真实实现（阶段三 Web3j）会携带 gas 信息；Mock 实现只回填地址与区块号。
 *
 * @param txHash      交易哈希（0x + 64 hex）
 * @param blockNumber 回执所在区块高度
 */
public record ChainCallResult(String txHash, long blockNumber) {
}
