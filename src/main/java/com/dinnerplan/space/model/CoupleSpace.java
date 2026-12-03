package com.dinnerplan.space.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 双人空间实体，对应表 {@code couple_space}。
 *
 * <p>双人空间是系统唯一的数据边界：晚餐计划、采购清单、自建菜谱都通过 space_id
 * 归属到某个空间。每个空间最多 2 名成员，member_count 是成员数的冗余缓存，
 * 加入时通过条件更新保证不超过上限。</p>
 *
 * <p>invite_code 是 6 位大写邀请码，全局唯一，供第二个人加入空间使用。</p>
 */
@Data
@TableName("couple_space")
public class CoupleSpace {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String inviteCode;
    private Integer memberCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
