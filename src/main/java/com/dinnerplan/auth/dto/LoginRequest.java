package com.dinnerplan.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;



@Data
public class LoginRequest {

    @NotBlank(message = "code 不能为空")
    @Size(max = 128, message = "code 长度不能超过 128")
    private String code;

    @Size(max = 32, message = "昵称长度不能超过 32")
    private String nickname;

    @Size(max = 512, message = "头像地址过长")
    private String avatarUrl;
}
