package com.charitychain.common.constant;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 角色白名单解析测试：大小写不敏感、非法值拒绝、管理员不可通过创建接口开通。 */
class UserRoleTest {

    @Test
    @DisplayName("角色解析大小写不敏感")
    void parseCaseInsensitive() {
        assertThat(UserRole.from(" org ")).isEqualTo(UserRole.ORG);
        assertThat(UserRole.from("SYS_ADMIN")).isEqualTo(UserRole.SYS_ADMIN);
    }

    @Test
    @DisplayName("非法角色按 ERR-20010 拒绝")
    void rejectInvalidRole() {
        assertThatThrownBy(() -> UserRole.from("GOD"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.ROLE_INVALID);
    }

    @Test
    @DisplayName("创建接口禁止开通管理员角色（防提权）")
    void rejectCreatingAdmin() {
        assertThatThrownBy(() -> UserRole.creatable("SYS_ADMIN"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.ROLE_INVALID);
        assertThat(UserRole.creatable("USER")).isEqualTo(UserRole.USER);
        assertThat(UserRole.creatable("org")).isEqualTo(UserRole.ORG);
    }
}
