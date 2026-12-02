package com.charitychain.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码编码器。单独成配置类而放在 {@code SecurityConfig} 里是有意的：
 * {@code AuthService} 同时依赖 PasswordEncoder 与（实现 UserStatusChecker 的）自身 bean，
 * SecurityConfig 又依赖 AuthService——三者放一处会构成循环依赖，启动即失败。
 */
@Configuration
public class CryptoConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // cost=10 是文档 2.4 的约定：单次哈希约 60~80ms，安全与演示速度的平衡点
        return new BCryptPasswordEncoder(10);
    }
}
