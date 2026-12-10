package com.charitychain.chain.web3j;

import com.charitychain.chain.properties.Web3jProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.tx.response.TransactionReceiptProcessor;

import java.util.concurrent.TimeUnit;

/**
 * Web3j 装配（文档 8.4），仅在 {@code app.chain.gateway-mode=web3j} 时生效。
 *
 * <p>默认 mock 模式下本配置类完全不加载：不要求节点可达、不要求私钥，
 * 因此既有开发环境与 120 项测试不受影响。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "app.chain", name = "gateway-mode", havingValue = "web3j")
public class Web3jConfig {

    private static final Logger log = LoggerFactory.getLogger(Web3jConfig.class);

    @Bean
    public ResolvedChainConfig resolvedChainConfig(Web3jProperties props, ObjectMapper objectMapper) {
        return ResolvedChainConfig.from(props, objectMapper);
    }

    @Bean(destroyMethod = "shutdown")
    public Web3j web3j(ResolvedChainConfig config) {
        okhttp3.OkHttpClient client = HttpService.getOkHttpClientBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build();
        return Web3j.build(new HttpService(config.rpcUrl(), client));
    }

    @Bean
    public Credentials operatorCredentials(Web3jProperties props) {
        if (!props.hasPrivateKey()) {
            throw new IllegalStateException(
                    "web3j 模式必须配置 CHAIN_OPERATOR_PRIVATE_KEY（禁止提交真实私钥）");
        }
        // 只记录地址，绝不输出私钥
        Credentials credentials = Credentials.create(props.operatorPrivateKey().trim());
        log.info("[web3j] 运营方地址 {}", credentials.getAddress());
        return credentials;
    }

    /**
     * 注意 bean 名不能叫 {@code transactionManager}：那是 Spring Boot JDBC 自动配置
     * 为数据源事务管理器占用的名字，重名会在 Bean 覆盖被禁用时直接导致启动失败。
     * 这里按 org.web3j.tx.TransactionManager 类型注入，名字改掉不影响调用方。
     */
    @Bean
    public TransactionManager chainTransactionManager(Web3j web3j, Credentials credentials,
                                                      ResolvedChainConfig config) {
        return new RawTransactionManager(web3j, credentials, config.chainId());
    }

    @Bean
    public ContractGasProvider gasProvider(ResolvedChainConfig config) {
        return new StaticGasProvider(config.gasPrice(), config.gasLimit());
    }

    @Bean
    public TransactionReceiptProcessor receiptProcessor(Web3j web3j, ResolvedChainConfig config) {
        long pollMs = 1_000L;
        int attempts = (int) Math.max(1, config.receiptTimeoutSeconds() * 1_000L / pollMs);
        return new PollingTransactionReceiptProcessor(web3j, pollMs, attempts);
    }

    /**
     * 启动时校验合约地址上确有代码：地址填错时立即失败，而不是等第一次捐赠才报错。
     * 节点暂时不可达时只告警不阻断启动，调度器会在发交易时按瞬时故障重试。
     */
    @Bean
    public ApplicationRunner web3jHealthChecker(Web3j web3j, ResolvedChainConfig config) {
        return args -> {
            try {
                String code = web3j.ethGetCode(config.contractAddress(), DefaultBlockParameterName.LATEST)
                        .send().getCode();
                if (code == null || code.length() <= 2) {
                    throw new IllegalStateException("合约地址 " + config.contractAddress()
                            + " 上没有代码，请检查 CHAIN_CONTRACT_ADDRESS 或重新部署");
                }
                log.info("[web3j] 合约 {} 校验通过 chainId={}", config.contractAddress(), config.chainId());
            } catch (IllegalStateException ex) {
                throw ex;
            } catch (Exception ex) {
                log.warn("[web3j] 启动时无法连接节点 {}：{}", config.rpcUrl(), ex.getMessage());
            }
        };
    }
}
