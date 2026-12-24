package com.hmdp.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.NotificationVO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Notification;
import com.hmdp.mapper.NotificationMapper;
import com.hmdp.service.INotificationService;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification>
        implements INotificationService {

    @Override
    public void notify(Long userId, Long fromUserId, String type, String content, Long targetId) {
        if (userId == null || userId.equals(fromUserId)) {
            return;
        }
        try {
            save(new Notification()
                    .setUserId(userId)
                    .setFromUserId(fromUserId)
                    .setType(type)
                    .setContent(content == null ? "" : content)
                    .setTargetId(targetId)
                    .setIsRead(0));
        } catch (Exception e) {
            // 通知属于旁路能力，失败只记录日志，不影响点赞/评论/关注主流程
            log.warn("发送通知失败 userId={} type={}: {}", userId, type, e.getMessage());
        }
    }

    @Override
    public Result list(Integer current, Integer pageSize) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 20 : Math.max(1, Math.min(pageSize, 50));
        List<NotificationVO> list = getBaseMapper().selectByUser(user.getId(), (page - 1) * size, size);
        return Result.ok(list);
    }

    @Override
    public Result unreadCount() {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.ok(0);
        }
        Long count = lambdaQuery()
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getIsRead, 0)
                .count();
        return Result.ok(count == null ? 0 : count);
    }

    @Override
    public Result markRead(Long id) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        Notification n = getById(id);
        if (n == null || !user.getId().equals(n.getUserId())) {
            return Result.fail("通知不存在");
        }
        lambdaUpdate().set(Notification::getIsRead, 1)
                .eq(Notification::getId, id).eq(Notification::getUserId, user.getId()).update();
        return Result.ok();
    }

    @Override
    public Result markAllRead() {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        lambdaUpdate().set(Notification::getIsRead, 1)
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getIsRead, 0)
                .update();
        return Result.ok();
    }
}
