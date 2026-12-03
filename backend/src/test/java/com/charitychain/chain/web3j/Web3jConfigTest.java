package com.charitychain.chain.web3j;

import com.charitychain.chain.properties.ChainProperties;
import com.charitychain.chain.properties.Web3jProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.protocol.Web3j;

import static org.assertj.core.api.Assertions.assertThat;

/** 配置切换测试：默认 mock 模式不得加载任何 Web3j Bean。 */
class Web3jConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Web3jConfig.class, TestBeans.class))
            .withPropertyValues(
                    "app.chain.rpc-url=http://127.0.0.1:8545",
                    "app.chain.chain-id=31337",
                    "app.chain.operator-private-key=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80");

    @Test
    void mockModeDoesNotLoadWeb3jBeans() {
        runner.withPropertyValues("app.chain.gateway-mode=mock").run(context -> {
            assertThat(context).doesNotHaveBean(Web3j.class);
            assertThat(context).doesNotHaveBean(ResolvedChainConfig.class);
            assertThat(context).hasSingleBean(ChainProperties.class);
        });
    }

    @Test
    void web3jModeLoadsConfigAndResolvesDeployedAddress() {
        runner.withPropertyValues("app.chain.gateway-mode=web3j").run(context -> {
            assertThat(context).hasSingleBean(Web3j.class);
            assertThat(context).hasSingleBean(ResolvedChainConfig.class);
            assertThat(context.getBean(ResolvedChainConfig.class).contractAddress())
                    .isEqualTo("0x5FbDB2315678afecb367f032d93F642f64180aa3");
            assertThat(context.getBean(ResolvedChainConfig.class).chainId()).isEqualTo(31337L);
        });
    }

    @Test
    void explicitContractAddressOverridesDeploymentFile() {
        runner.withPropertyValues("app.chain.gateway-mode=web3j",
                "app.chain.contract-address=0x1234567890123456789012345678901234567890")
                .run(context -> assertThat(context.getBean(ResolvedChainConfig.class).contractAddress())
                        .isEqualTo("0x1234567890123456789012345678901234567890"));
    }

    /** 提供 Web3jConfig 所需的基础设施 Bean（不触发真实 RPC）。 */
    @Configuration
    @EnableConfigurationProperties({Web3jProperties.class, ChainProperties.class})
    static class TestBeans {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }
}
