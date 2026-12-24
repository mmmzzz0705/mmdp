package com.hmdp.controller;


import com.hmdp.dto.Result;
import com.hmdp.service.IFollowService;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;

/**
 ** <p>
 *  前端控制器
 * </p>
 */
@RestController
@RequestMapping("/follow")
public class FollowController {

    @Resource
    private IFollowService iFollowService;

    @PutMapping("/{id}/{isFollow}")
    public Result follow(@PathVariable("id") Long followUserId, @PathVariable("isFollow") Boolean isFollow){
        return iFollowService.follow(followUserId, isFollow);
    }

    @GetMapping("/or/not/{id}")
    public Result isFollow(@PathVariable("id") Long followUserId){
        return iFollowService.isFollow(followUserId);
    }

    @GetMapping("/common/{id}")
    public Result followCommons(@PathVariable("id") Long id){
        return iFollowService.followCommons(id);
    }

    @GetMapping("/following/{id}")
    public Result following(@PathVariable("id") Long id,
                            @RequestParam(value = "current", defaultValue = "1") Integer current,
                            @RequestParam(value = "pageSize", defaultValue = "20") Integer pageSize) {
        return iFollowService.queryFollowing(id, current, pageSize);
    }

    @GetMapping("/fans/{id}")
    public Result fans(@PathVariable("id") Long id,
                       @RequestParam(value = "current", defaultValue = "1") Integer current,
                       @RequestParam(value = "pageSize", defaultValue = "20") Integer pageSize) {
        return iFollowService.queryFans(id, current, pageSize);
    }
}
