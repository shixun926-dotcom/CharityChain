package com.charitychain.project.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * API-30 发布执行进度请求。
 */
public record ProgressCreateReq(

        @NotBlank(message = "进度标题不能为空")
        @Size(max = 100, message = "进度标题最长 100 字")
        String title,

        @NotBlank(message = "进度内容不能为空")
        @Size(max = 10000, message = "进度内容过长")
        String content,

        @Min(value = 0, message = "进度不能小于 0")
        @Max(value = 100, message = "进度不能大于 100")
        Integer progressPercent
) {
}
