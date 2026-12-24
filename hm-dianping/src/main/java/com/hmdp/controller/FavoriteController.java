package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.IFavoriteService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 收藏（均需登录）
 */
@RestController
@RequestMapping("/favorite")
public class FavoriteController {

    @Resource
    private IFavoriteService favoriteService;

    /** targetType：1 商户 2 笔记 */
    @PostMapping("/{type}/{id}")
    public Result toggle(@PathVariable("type") Integer type, @PathVariable("id") Long id) {
        return favoriteService.toggle(type, id);
    }

    @GetMapping("/is/{type}/{id}")
    public Result isFavorite(@PathVariable("type") Integer type, @PathVariable("id") Long id) {
        return favoriteService.isFavorite(type, id);
    }

    @GetMapping("/list")
    public Result list(@RequestParam(value = "type", defaultValue = "1") Integer type,
                       @RequestParam(value = "current", defaultValue = "1") Integer current,
                       @RequestParam(value = "pageSize", defaultValue = "20") Integer pageSize) {
        return favoriteService.list(type, current, pageSize);
    }
}
