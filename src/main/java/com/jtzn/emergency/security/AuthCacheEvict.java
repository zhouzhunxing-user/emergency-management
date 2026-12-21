package com.jtzn.emergency.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 权限来源变更标记：标注在会改变用户角色、菜单或机构状态的写方法上。
 * <p>
 * 方法成功返回后由切面统一递增权限缓存版本，保证权限变更立即生效。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuthCacheEvict {
}
