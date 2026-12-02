package com.charitychain;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 善链 CharityChain 后端启动类。
 *
 * <p>阶段二（业务主线）起依赖 MySQL：数据源按 {@code DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD}
 * 环境变量连接；JWT 密钥必须提供 {@code APP_JWT_SECRET}。链节点依赖仍在阶段三引入
 * （当前上链走 Mock 网关，见 {@code chain.gateway} 包）。</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CharityChainApplication {

    public static void main(String[] args) {
        SpringApplication.run(CharityChainApplication.class, args);
    }
}
