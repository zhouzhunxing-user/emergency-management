package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

import java.util.List;

/**
 * 菜单组件与图标选项。
 */
@Data
public class MenuOptionsVO {
    private List<String> components;
    private List<String> icons;
}
