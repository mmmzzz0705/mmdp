package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.INotificationService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内通知（均需登录，未在白名单内）
 */
@RestController
@RequestMapping("/notification")
public class NotificationController {

    @Resource
    private INotificationService notificationService;

    @GetMapping("/list")
    public Result list(@RequestParam(value = "current", defaultValue = "1") Integer current,
                       @RequestParam(value = "pageSize", defaultValue = "20") Integer pageSize) {
        return notificationService.list(current, pageSize);
    }

    @GetMapping("/unread-count")
    public Result unreadCount() {
        return notificationService.unreadCount();
    }

    @PostMapping("/read/{id}")
    public Result markRead(@PathVariable("id") Long id) {
        return notificationService.markRead(id);
    }

    @PostMapping("/read-all")
    public Result markAllRead() {
        return notificationService.markAllRead();
    }
}
