package com.charitychain.chain.web3j;

import com.charitychain.chain.properties.Web3jProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.math.BigInteger;

/**
 * 解析后的链连接配置：环境变量优先，合约地址留空时回退到部署脚本输出的
 * {@code classpath:chain/deployment.json}（文档 8.4 / 附录）。
 *
 * @param contractAddress      合约地址
 * @param chainId              链 ID
 * @param rpcUrl               RPC 地址
 * @param gasPrice             gas 单价
 * @param gasLimit             gas 上限
 * @param receiptTimeoutSeconds 回执轮询超时
 */
public record ResolvedChainConfig(String contractAddress, long chainId, String rpcUrl,
                                  BigInteger gasPrice, BigInteger gasLimit,
                                  long receiptTimeoutSeconds) {

    public static ResolvedChainConfig from(Web3jProperties props, ObjectMapper objectMapper) {
        String address = props.contractAddress();
        if (address == null || address.isBlank()) {
            address = readDeployedAddress(objectMapper);
        }
        return new ResolvedChainConfig(address, props.chainId(), props.rpcUrl(),
                props.gasPrice(), props.gasLimit(), props.receiptTimeoutSeconds());
    }

    private static String readDeployedAddress(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource("chain/deployment.json").getInputStream()) {
            JsonNode node = objectMapper.readTree(in);
            String address = node.path("address").asText(null);
            if (address == null || address.isBlank()) {
                throw new IllegalStateException("deployment.json 缺少 address，请先执行 deploy.js");
            }
            return address;
        } catch (Exception ex) {
            throw new IllegalStateException("读取 chain/deployment.json 失败，请设置 CHAIN_CONTRACT_ADDRESS", ex);
        }
    }
}
