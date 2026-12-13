package com.jtzn.emergency.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.jtzn.emergency.common.constant.Constants;
import com.jtzn.emergency.security.SecurityUtils;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 审计字段自动填充处理器，填充创建者、更新者和审计时间。
 */
@Component
public class AutoFillMetaObjectHandler implements MetaObjectHandler {

    /** 业务时区，审计时间统一按北京时间落库 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    /**
     * 插入时填充
     *
     * @param metaObject 元数据对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        fillIfEmpty(metaObject, Constants.FIELD_CREATE_BY, userId);
        fillIfEmpty(metaObject, Constants.FIELD_CREATE_TIME, now);
        fillIfEmpty(metaObject, Constants.FIELD_UPDATE_BY, userId);
        fillIfEmpty(metaObject, Constants.FIELD_UPDATE_TIME, now);
    }

    /**
     * 更新时填充
     *
     * @param metaObject 元数据对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        setIfPresent(metaObject, Constants.FIELD_UPDATE_TIME, LocalDateTime.now(BUSINESS_ZONE));
        SecurityUtils.getCurrentUserId().ifPresent(userId ->
                setIfPresent(metaObject, Constants.FIELD_UPDATE_BY, userId));
    }

    /**
     * 字段为空时才填充
     *
     * @param metaObject 元数据对象
     * @param fieldName  字段名
     * @param value      填充值
     */
    private static void fillIfEmpty(MetaObject metaObject, String fieldName, Object value) {
        if (metaObject.hasGetter(fieldName) && metaObject.hasSetter(fieldName)
                && ObjectUtils.isEmpty(metaObject.getValue(fieldName))) {
            metaObject.setValue(fieldName, value);
        }
    }

    /**
     * 字段存在即设置
     *
     * @param metaObject 元数据对象
     * @param fieldName  字段名
     * @param value      填充值
     */
    private static void setIfPresent(MetaObject metaObject, String fieldName, Object value) {
        if (metaObject.hasSetter(fieldName)) {
            metaObject.setValue(fieldName, value);
        }
    }
}
