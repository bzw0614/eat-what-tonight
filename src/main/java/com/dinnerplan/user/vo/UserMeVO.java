package com.dinnerplan.user.vo;

import lombok.Data;



@Data
public class UserMeVO {

    private Long id;
    private String nickname;
    private String avatarUrl;
    private Long spaceId;
    private String spaceName;
    private String memberRole;
}
