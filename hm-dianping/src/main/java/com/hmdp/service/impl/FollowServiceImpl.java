package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.IFollowService;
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

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        Long userId = UserHolder.getUser().getId();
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
            }
        }
        return Result.ok();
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
