package com.hmdp.dto;

import lombok.Data;

@Data
public class UserDTO {
    private Long id;
    private String nickName;
    private String icon;
    private String email;
    private String phone;
    /** 角色：0 普通用户，1 商家，2 管理员 */
    private Integer role;
}
