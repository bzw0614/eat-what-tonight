package com.dinnerplan.space.vo;

import java.time.LocalDateTime;
import lombok.Data;



@Data
public class SpaceMemberVO {

    private Long userId;
    private String nickname;
    private String avatarUrl;
    private String memberRole;
    private LocalDateTime joinedAt;
}
