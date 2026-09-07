package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/** 管理员手动解封用户请求。 */
@Data
public class UnbanUserRequestDTO {

    @NotBlank(message = "解封原因不能为空")
    @Size(max = 500, message = "解封原因不能超过 500 个字符")
    private String reason;
}
