package com.dinnerplan.space.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;



@Data
public class JoinSpaceRequest {

    @NotBlank(message = "邀请码不能为空")
    @Size(max = 10, message = "邀请码长度不正确")
    private String inviteCode;
}
