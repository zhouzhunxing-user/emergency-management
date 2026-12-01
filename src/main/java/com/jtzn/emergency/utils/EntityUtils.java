package com.jtzn.emergency.utils;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.StrUtil;

import java.lang.reflect.Field;
import java.util.Objects;

/**
 * 实体属性处理工具，统一处理实体复制时的空值覆盖问题
 */
public class EntityUtils {

    /**
     * 创建忽略 null 值的复制配置，空字符串仍会正常复制
     *
     * @return 复制选项
     */
    public static CopyOptions ignoreNull() {
        return CopyOptions.create().setIgnoreNullValue(true);
    }

    /**
     * 创建忽略 null 和空白字符串的复制配置，用于编辑接口
     *
     * <p>源对象中未传字段、null、空字符串或空白字符串，均表示不修改数据库原值。</p>
     *
     * @param bean 复制的源对象，其空白字符串字段会被转换为 null
     * @return 复制选项
     */
    public static CopyOptions ignoreNullAndBlank(Object bean) {
        blankToNull(bean);
        return CopyOptions.create().setIgnoreNullValue(true);
    }

    /**
     * 将对象当前类中声明的空白字符串字段转换为 null，父类字段不处理
     *
     * @param bean 待处理对象，为 null 时不做任何处理
     */
    private static void blankToNull(Object bean) {
        if (bean == null) {
            return;
        }
        for (Field field : bean.getClass().getDeclaredFields()) {
            if (field.getType() != String.class) {
                continue;
            }
            field.setAccessible(true);
            try {
                Object value = field.get(bean);
                if (value instanceof String && StrUtil.isBlank((String) value)) {
                    field.set(bean, null);
                }
            } catch (IllegalAccessException ignored) {
                /* 字段不可访问时跳过，不影响其他字段处理 */
            }
        }
    }

    /**
     * 用源对象的非空字段补齐目标对象中的空字段，直接修改目标对象
     *
     * @param source 提供补齐值的源对象，不能为 null
     * @param target 需要补齐的目标对象，不能为 null
     */
    public static void mergeNonNullProperties(Object source, Object target) {
        Objects.requireNonNull(source, "Source object cannot be null");
        Objects.requireNonNull(target, "Target object cannot be null");

        for (Field field : source.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            try {
                Object sourceValue = field.get(source);
                Object targetValue = field.get(target);
                if (targetValue == null && sourceValue != null) {
                    field.set(target, sourceValue);
                }
            } catch (IllegalAccessException e) {
                throw new RuntimeException("Failed to access field: " + field.getName(), e);
            }
        }
    }
}
