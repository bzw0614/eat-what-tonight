package com.dinnerplan.space.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;



@Data
public class CreateSpaceRequest {

    @Size(max = 20, message = "空间名长度不能超过 20")
    private String name;
}
