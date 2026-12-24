package com.hmdp.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知列表视图（带触发人昵称/头像）
 */
@Data
public class NotificationVO {
    private Long id;
    private Long userId;
    private Long fromUserId;
    private String type;
    private String content;
    private Long targetId;
    private Integer isRead;
    private LocalDateTime createTime;
    private String fromNickName;
    private String fromIcon;
}
