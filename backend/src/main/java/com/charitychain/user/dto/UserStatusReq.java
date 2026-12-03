package com.charitychain.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** API-09 启用/禁用账号请求。 */
public record UserStatusReq(

        @NotNull(message = "状态不能为空")
        @Pattern(regexp = "0|1", message = "状态只能是 0（禁用）或 1（启用）")
        String status
) {
    public boolean enabled() {
        return "1".equals(status);
    }
}
