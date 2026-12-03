package com.dinnerplan.space.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;



@Data
public class SpaceVO {

    private Long id;
    private String name;
    private String inviteCode;
    private Integer memberCount;
    private Integer maxMembers;
    private String myRole;
    private LocalDateTime createdAt;
    private List<SpaceMemberVO> members;
}
