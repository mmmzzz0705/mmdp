package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.dto.NotificationVO;
import com.hmdp.entity.Notification;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface NotificationMapper extends BaseMapper<Notification> {

    @Select("SELECT n.id, n.user_id, n.from_user_id, n.type, n.content, n.target_id, n.is_read, "
            + "n.create_time, u.nick_name AS from_nick_name, u.icon AS from_icon "
            + "FROM tb_notification n LEFT JOIN tb_user u ON n.from_user_id = u.id "
            + "WHERE n.user_id = #{userId} "
            + "ORDER BY n.create_time DESC, n.id DESC LIMIT #{offset}, #{size}")
    List<NotificationVO> selectByUser(@Param("userId") Long userId,
                                      @Param("offset") int offset,
                                      @Param("size") int size);
}
