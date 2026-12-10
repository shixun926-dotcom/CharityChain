package com.charitychain.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置（Q-10）。
 *
 * <p>只定义 JWT 的 securityScheme，<b>不</b>给 OpenAPI 加全局 security requirement：
 * 那样会把公开接口（项目列表、核验）也标成需要登录，与实现相反。
 * 需要鉴权的接口在文档里点 Authorize 填 token 即可。</p>
 *
 * <p>⚠️ Swagger UI 会把全部接口结构暴露出来。课程演示环境可以公开；
 * 若上公网，请在 nginx 或 SecurityConfig 里限制来源。</p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI charityChainOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("善链 CharityChain API")
                        .version("v2.0")
                        .description("""
                                公益捐赠透明追踪平台后端接口。

                                - 除公开查询与登录注册外，均需 `Authorization: Bearer <token>`
                                - 金额一律以「分」为单位的整数传输
                                - 时间入参用带偏移的 ISO-8601，出参为 UTC ISO-8601
                                - 创建捐赠需带 `Idempotency-Key` 请求头
                                """)
                        .contact(new Contact().name("CharityChain")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录接口拿到的 accessToken")));
    }
}
