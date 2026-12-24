package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import com.hmdp.entity.UserInfo;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.IFollowService;
import com.hmdp.service.INotificationService;
import com.hmdp.service.IUserInfoService;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 关注服务：共同关注以 DB 为唯一数据源；Redis Set 仅作辅助缓存并设 TTL，
 * 避免双数据源不一致与历史关注未回填的问题。
 */
@Slf4j
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    private static final long FOLLOW_SET_TTL_DAYS = 30L;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private INotificationService notificationService;

    @Resource
    private IUserInfoService userInfoService;

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        UserDTO current = UserHolder.getUser();
        if (current == null) {
            return Result.fail("请先登录");
        }
        Long userId = current.getId();
        String key = "follow:" + userId;
        if (Boolean.TRUE.equals(isFollow)) {
            if (followUserId.equals(userId)) {
                return Result.fail("不能关注自己");
            }
            Long exists = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
            if (exists != null && exists > 0) {
                return Result.ok();
            }
            Follow follow = new Follow();
            follow.setUserId(userId);
            follow.setFollowUserId(followUserId);
            try {
                if (save(follow)) {
                    stringRedisTemplate.opsForSet().add(key, followUserId.toString());
                    stringRedisTemplate.expire(key, FOLLOW_SET_TTL_DAYS, TimeUnit.DAYS);
                    adjustUserInfo(followUserId, true, 1);
                    adjustUserInfo(userId, false, 1);
                    notificationService.notify(followUserId, userId, "follow",
                            (current.getNickName() == null ? "有人" : current.getNickName()) + " 关注了你", userId);
                }
            } catch (DuplicateKeyException e) {
                // 并发重复关注：唯一索引兜底，视为已关注
                log.debug("重复关注 user={} target={}", userId, followUserId);
            }
        } else {
            boolean isSuccess = remove(new QueryWrapper<Follow>()
                    .eq("user_id", userId)
                    .eq("follow_user_id", followUserId));
            if (isSuccess) {
                stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
                Long size = stringRedisTemplate.opsForSet().size(key);
                if (size == null || size == 0) {
                    stringRedisTemplate.delete(key);
                }
                adjustUserInfo(followUserId, true, -1);
                adjustUserInfo(userId, false, -1);
            }
        }
        return Result.ok();
    }

    /** 维护 tb_user_info.fans / followee 计数（无记录时按需创建） */
    private void adjustUserInfo(Long userId, boolean fans, int delta) {
        try {
            UserInfo info = userInfoService.getById(userId);
            if (info == null) {
                if (delta <= 0) {
                    return;
                }
                UserInfo created = new UserInfo().setUserId(userId)
                        .setFans(fans ? 1 : 0)
                        .setFollowee(fans ? 0 : 1);
                userInfoService.save(created);
                return;
            }
            String column = fans ? "fans" : "followee";
            userInfoService.lambdaUpdate()
                    .setSql(column + " = GREATEST(IFNULL(" + column + ", 0) + " + delta + ", 0)")
                    .eq(UserInfo::getUserId, userId)
                    .update();
        } catch (Exception e) {
            log.warn("更新关注计数失败 userId={}: {}", userId, e.getMessage());
        }
    }

    @Override
    public Result queryFollowing(Long userId, Integer current, Integer pageSize) {
        return queryFollowList(userId, current, pageSize, true);
    }

    @Override
    public Result queryFans(Long userId, Integer current, Integer pageSize) {
        return queryFollowList(userId, current, pageSize, false);
    }

    private Result queryFollowList(Long userId, Integer current, Integer pageSize, boolean following) {
        if (userId == null) {
            return Result.fail("缺少用户id");
        }
        int page = current == null || current < 1 ? 1 : current;
        int size = pageSize == null ? 20 : Math.max(1, Math.min(pageSize, 50));
        List<UserDTO> list = following
                ? getBaseMapper().selectFollowing(userId, (page - 1) * size, size)
                : getBaseMapper().selectFans(userId, (page - 1) * size, size);
        return Result.ok(list);
    }

    @Override
    public Result isFollow(Long followUserId) {
        Long userId = UserHolder.getUser().getId();
        Long count = query().eq("user_id", userId)
                .eq("follow_user_id", followUserId).count();
        return Result.ok(count > 0);
    }

    @Override
    public Result followCommons(Long id) {
        Long userId = UserHolder.getUser().getId();
        List<UserDTO> users = getBaseMapper().selectCommonFollowers(userId, id);
        return Result.ok(users == null ? Collections.emptyList() : users);
    }
}
