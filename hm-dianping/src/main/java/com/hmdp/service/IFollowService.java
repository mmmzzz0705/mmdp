package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.entity.Follow;
import com.baomidou.mybatisplus.spring.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 */
public interface IFollowService extends IService<Follow> {

    Result follow(Long followUserId, Boolean isFollow);

    Result isFollow(Long followUserId);

    Result followCommons(Long id);

    /** 关注列表 */
    Result queryFollowing(Long userId, Integer current, Integer pageSize);

    /** 粉丝列表 */
    Result queryFans(Long userId, Integer current, Integer pageSize);
}
