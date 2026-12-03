package com.dinnerplan.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserVO {

    private Long id;
    private String nickname;
    private String avatarUrl;
}
