package com.dinnerplan.user.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 用户实体，对应表 {@code app_user}。
 *
 * <p>微信登录用户。openid 全局唯一，仅用于服务端识别身份，不返回给前端；
 * 昵称、头像可选，未填写时前端显示“我”。</p>
 *
 * <p>一个用户同一时间只能属于一个双人空间，由 {@code couple_space_member.user_id}
 * 唯一键保证。</p>
 */
@Data
@TableName("app_user")
public class AppUser {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String openid;
    private String nickname;
    private String avatarUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
