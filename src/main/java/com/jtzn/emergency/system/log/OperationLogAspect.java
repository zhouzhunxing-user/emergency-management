package com.jtzn.emergency.system.log;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.SysOperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * 业务留痕切面：采集操作人、机构、对象和结果，不复制请求正文或异常原文。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    /** 文本字段最大长度 */
    private static final int MAX_TEXT = 500;

    /** 对象ID候选读取方法，按优先级排序；全部业务实体主键优先于机构ID，末尾支持 record 的 id() 访问器 */
    private static final List<String> ID_GETTERS = List.of("getRecordId", "getHandoverId", "getScheduleId",
            "getTaskId", "getCallId", "getItemId", "getUserId", "getRoleId", "getMenuId", "getDeptId",
            "getCertId", "getStaffId", "getTeamId", "getEmergencyOrgId", "getLinkId", "getExpertId",
            "getVehicleId", "getDriverId", "getCompanyId", "getWarehouseId", "getCategoryId",
            "getShiftId", "getGroupId", "getDictTypeId", "getDictDataId",
            "getPlanId", "getEventId", "getMaterialId", "getTransferId", "getReportId", "getDocId",
            "getTemplateId", "getMoveId", "getCheckId", "getOrgId", "getId", "id");

    /** 资源台账审核类型对应的对象类型 */
    private static final java.util.Map<String, String> RESOURCE_AUDIT_TYPES = java.util.Map.of(
            "org", "应急机构", "team", "救援队伍", "staff", "应急人员", "expert", "应急专家",
            "company", "运输企业", "vehicle", "运输车辆", "driver", "驾驶员");

    private final SysOperationLogService operationLogService;
    private final OperationLogRouteResolver routeResolver;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final ObjectProvider<ShiftSnapshotProvider> shiftSnapshotProvider;

    /**
     * 环绕所有控制器方法，对主要业务读取、写请求与导出留痕，成功与失败都记录。
     *
     * @param joinPoint 连接点
     * @return 业务返回值
     * @throws Throwable 业务异常
     */
    @Around("within(com.jtzn.emergency..controller.*) || within(com.jtzn.emergency.common.approval.ApprovalController)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return joinPoint.proceed();
        }
        String httpMethod = request.getMethod();
        String uri = request.getRequestURI();
        if (!routeResolver.shouldLog(httpMethod, uri)) {
            return joinPoint.proceed();
        }
        long start = System.currentTimeMillis();
        OperationLogRecorder.clearHandledFlag();
        try {
            Object result = joinPoint.proceed();
            if (!OperationLogRecorder.consumeHandledFlag()) {
                safeRecord(joinPoint, uri, httpMethod, result, null, start);
            }
            return result;
        } catch (Throwable ex) {
            OperationLogRecorder.clearHandledFlag();
            safeRecord(joinPoint, uri, httpMethod, null, ex, start);
            throw ex;
        }
    }

    /**
     * 获取当前请求。
     *
     * @return 当前请求，非 Web 线程返回 null
     */
    private HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
    }

    /**
     * 写入日志，失败只记录错误不阻断业务。
     *
     * @param joinPoint  连接点
     * @param uri        请求路径
     * @param httpMethod 请求方法
     * @param result     业务返回值
     * @param ex         业务异常
     * @param start      开始时间戳
     */
    private void safeRecord(ProceedingJoinPoint joinPoint, String uri, String httpMethod, Object result,
                            Throwable ex, long start) {
        try {
            operationLogService.record(buildEntry(joinPoint, uri, httpMethod, result, ex, start));
        } catch (Exception e) {
            log.error("写入审计日志失败：{}", e.getMessage(), e);
        }
    }

    /**
     * 组装日志内容。
     *
     * @param joinPoint  连接点
     * @param uri        请求路径
     * @param httpMethod 请求方法
     * @param result     业务返回值
     * @param ex         业务异常
     * @param start      开始时间戳
     * @return 日志内容
     */
    private OperationLogEntry buildEntry(ProceedingJoinPoint joinPoint, String uri, String httpMethod, Object result,
                                         Throwable ex, long start) {
        OperationLogEntry entry = new OperationLogEntry();
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        Long orgId = SecurityUtils.getCurrentOrgId().orElse(null);
        entry.setOperatorId(userId);
        entry.setOrgId(orgId);
        if (userId != null) {
            SysUser user = userMapper.selectById(userId);
            entry.setOperatorName(user == null ? null : user.getNickName());
        }
        if (orgId != null) {
            SysOrg org = orgMapper.selectById(orgId);
            entry.setOrgName(org == null ? null : org.getOrgName());
            ShiftSnapshotProvider provider = shiftSnapshotProvider.getIfAvailable();
            entry.setShiftName(provider == null ? null : provider.currentShiftName(orgId));
        }
        Object[] args = joinPoint.getArgs();
        String action = routeResolver.actionOf(httpMethod, uri);
        String objectType = routeResolver.objectTypeOf(uri);
        String cleanUri = uri.endsWith("/") && uri.length() > 1 ? uri.substring(0, uri.length() - 1) : uri;
        if ("/emgResourceLedger/audit".equals(cleanUri)) {
            Object auditRequest = findAuditRequest(args);
            if (auditRequest != null) {
                Object typeValue = invokeGetter(auditRequest, "type");
                if (typeValue instanceof String type && StringUtils.hasText(type)
                        && RESOURCE_AUDIT_TYPES.containsKey(type)) {
                    objectType = RESOURCE_AUDIT_TYPES.get(type);
                }
                Object approvedValue = invokeGetter(auditRequest, "approved");
                if (approvedValue instanceof Boolean approved) {
                    action = approved ? "审核通过" : "审核退回";
                }
            }
        }
        entry.setModule(routeResolver.moduleOf(uri));
        entry.setAction(action);
        entry.setObjectType(objectType);
        String objectId = uri.replaceFirst("^.*?/(\\d+)(?:/.*)?$", "$1");
        if (objectId.matches("[0-9]{1,19}")) {
            entry.setObjectId(objectId);
        } else if (routeResolver.isAccess(httpMethod, uri)) {
            entry.setObjectId(null);
        } else {
            String foundId = findObjectId(args);
            if (foundId == null && !"导入".equals(action)
                    && result instanceof ApiResult<?> api && api.getData() instanceof Long createdId) {
                foundId = String.valueOf(createdId);
            }
            entry.setObjectId(foundId);
        }
        entry.setSummary(buildSummary(action, objectType));

        boolean ok = ex == null && (!(result instanceof ApiResult<?> api) || "200".equals(api.getStatus()));
        entry.setResult(ok ? 1 : 0);
        entry.setErrorMsg(ok ? null : failureCategory(ex));
        entry.setDurationMs((int) (System.currentTimeMillis() - start));
        OperationLogSupport.fillRequestInfo(entry);
        return entry;
    }

    /**
     * 查找资源台账审核请求对象（具备 type() 与 approved() 访问器）。
     *
     * @param args 方法参数
     * @return 审核请求对象，未找到返回 null
     */
    private Object findAuditRequest(Object[] args) {
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            try {
                arg.getClass().getMethod("type");
                arg.getClass().getMethod("approved");
                return arg;
            } catch (NoSuchMethodException ignored) {
                // 非审核请求参数，继续查找
            }
        }
        return null;
    }

    /**
     * 从入参中提取业务对象ID。
     *
     * @param args 方法参数
     * @return 对象ID
     */
    private String findObjectId(Object[] args) {
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            if (arg instanceof Number number) {
                return String.valueOf(number.longValue());
            }
            for (String getter : ID_GETTERS) {
                Object value = invokeGetter(arg, getter);
                if (value instanceof Number number) {
                    return String.valueOf(number.longValue());
                }
            }
        }
        return null;
    }

    /**
     * 安全调用无参取值方法。
     *
     * @param source 对象
     * @param getter 方法名
     * @return 返回值
     */
    private Object invokeGetter(Object source, String getter) {
        try {
            return source.getClass().getMethod(getter).invoke(source);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 生成操作摘要。
     *
     * @param action      动作
     * @param objectType  对象类型
     * @return 摘要
     */
    private String buildSummary(String action, String objectType) {
        StringBuilder summary = new StringBuilder(action);
        if (StringUtils.hasText(objectType)) {
            summary.append(objectType);
        }
        return OperationLogSupport.abbreviate(summary.toString(), MAX_TEXT);
    }

    private String failureCategory(Throwable ex) {
        if (ex instanceof org.springframework.security.access.AccessDeniedException) return "无操作权限";
        if (ex instanceof com.jtzn.emergency.exception.ServiceException) return "业务规则拒绝";
        return ex == null ? "接口返回失败" : "请求执行异常";
    }
}
