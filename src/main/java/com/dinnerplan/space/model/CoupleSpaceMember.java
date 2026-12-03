package com.dinnerplan.space.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 空间成员关系实体，对应表 {@code couple_space_member}。
 *
 * <p>记录用户属于哪个双人空间及角色（CREATOR / MEMBER）。
 * {@code (space_id, user_id)} 唯一，且 {@code user_id} 单独唯一，
 * 因此一个用户同一时间只能属于一个空间。</p>
 */
@Data
@TableName("couple_space_member")
public class CoupleSpaceMember {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private Long userId;
    private String memberRole;
    private LocalDateTime joinedAt;
}
