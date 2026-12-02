package com.charitychain;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 善链 CharityChain 后端启动类。
 *
 * <p>当前阶段仅落地公共层（统一响应、异常、校验、摘要、单号），
 * 尚未引入持久层与链交互，因此启动不依赖 MySQL 与链节点。</p>
 */
@SpringBootApplication
public class CharityChainApplication {

    public static void main(String[] args) {
        SpringApplication.run(CharityChainApplication.class, args);
    }
}
