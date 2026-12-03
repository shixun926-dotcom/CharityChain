package com.charitychain.chain.gateway;

/**
 * 链上回执。
 *
 * @param txHash          交易哈希（0x + 64 hex）
 * @param blockNumber     回执所在区块高度
 * @param contractAddress 实际合约地址；Mock 网关留空，由执行器填占位地址
 * @param fromAddress     实际发送方地址；Mock 网关留空
 */
public record ChainCallResult(String txHash, long blockNumber,
                              String contractAddress, String fromAddress) {

    /** Mock 网关沿用两参构造；Web3j 网关用四参回传真实地址。 */
    public ChainCallResult(String txHash, long blockNumber) {
        this(txHash, blockNumber, null, null);
    }
}
