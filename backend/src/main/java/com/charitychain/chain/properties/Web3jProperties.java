package com.charitychain.chain.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigInteger;

/**
 * Web3j 连接参数（文档 8.4）。仅当 {@code app.chain.gateway-mode=web3j} 时被网关/账本使用；
 * mock 模式下这些属性即使为空也不影响业务。
 *
 * <p>与 {@link ChainProperties} 共用 {@code app.chain} 前缀，但字段互不重叠：
 * 调度参数与链连接参数分离，切换网关不动调度代码。</p>
 *
 * @param rpcUrl               节点 RPC 地址
 * @param chainId              链 ID（Hardhat 本地为 31337）
 * @param contractAddress      合约地址；留空时网关从 classpath 的 deployment.json 读取
 * @param operatorPrivateKey   运营方私钥，只来自环境变量，禁止落库与打日志
 * @param gasPrice             gas 单价（wei）
 * @param gasLimit             gas 上限
 * @param receiptTimeoutSeconds 回执轮询超时（秒）
 */
@ConfigurationProperties(prefix = "app.chain")
public record Web3jProperties(String rpcUrl, long chainId, String contractAddress,
                              String operatorPrivateKey, BigInteger gasPrice, BigInteger gasLimit,
                              long receiptTimeoutSeconds) {

    public Web3jProperties {
        if (rpcUrl == null || rpcUrl.isBlank()) {
            rpcUrl = "http://127.0.0.1:8545";
        }
        if (chainId <= 0) {
            chainId = 31337L;
        }
        if (gasPrice == null || gasPrice.signum() <= 0) {
            gasPrice = BigInteger.valueOf(2_000_000_000L);
        }
        if (gasLimit == null || gasLimit.signum() <= 0) {
            gasLimit = BigInteger.valueOf(3_000_000L);
        }
        if (receiptTimeoutSeconds <= 0) {
            receiptTimeoutSeconds = 30L;
        }
    }

    /** 运营方私钥是否已配置（不返回明文）。 */
    public boolean hasPrivateKey() {
        return operatorPrivateKey != null && !operatorPrivateKey.isBlank();
    }
}
