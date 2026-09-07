package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;

/** 管理员封禁用户请求。 */
@Data
public class BanUserRequestDTO {

    @NotBlank(message = "封禁原因不能为空")
    @Size(max = 500, message = "封禁原因不能超过 500 个字符")
    private String reason;

    @Size(max = 1000, message = "内部备注不能超过 1000 个字符")
    private String internalRemark;

    /** 为空表示永久封禁。 */
    private LocalDateTime endAt;
}
