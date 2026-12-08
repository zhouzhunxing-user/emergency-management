package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 当前用户信息响应。
 */
@Data
public class UserInfoVO {

    /** 用户基础信息 */
    private UserDTO user;

    /** 当前机构ID */
    private Long currentOrgId;

    /** 可访问机构选项 */
    private List<OrgOptionVO> orgOptions = new ArrayList<>();

    /** 是否包含下级 */
    private Boolean includeChildren;

    /** 是否只读 */
    private Boolean readOnly;

    /** 角色编码 */
    private List<String> roles = new ArrayList<>();

    /** 角色名称，前端优先展示 */
    private List<String> roleNames = new ArrayList<>();

    /** 动态菜单树 */
    private List<MenuVO> menus = new ArrayList<>();

    /** 按钮权限标识 */
    private List<String> permissions = new ArrayList<>();

    /**
     * 用户基础信息。
     */
    @Data
    public static class UserDTO {
        private Long userId;
        private String username;
        private String nickName;
        private Long orgId;
        private Long deptId;
        private String deptName;
        private String phone;
    }

    /**
     * 机构选项。
     */
    @Data
    public static class OrgOptionVO {
        private Long orgId;
        private String orgName;
        private Long parentId;
        private Integer orgLevel;
        private Boolean hasChildren;
    }

    /**
     * 菜单节点。
     */
    @Data
    public static class MenuVO {
        private Long menuId;
        private Long parentId;
        private String menuName;
        private String menuType;
        private String route;
        private String component;
        private String perms;
        private String icon;
        private Integer visible;
        private List<MenuVO> children = new ArrayList<>();
    }
}
