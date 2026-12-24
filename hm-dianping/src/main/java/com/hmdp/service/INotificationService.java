package com.hmdp.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.hmdp.dto.Result;
import com.hmdp.entity.Notification;

public interface INotificationService extends IService<Notification> {

    /** 发送通知（自己触发自己的动作不通知；失败不影响主流程） */
    void notify(Long userId, Long fromUserId, String type, String content, Long targetId);

    Result list(Integer current, Integer pageSize);

    Result unreadCount();

    Result markRead(Long id);

    Result markAllRead();
}
