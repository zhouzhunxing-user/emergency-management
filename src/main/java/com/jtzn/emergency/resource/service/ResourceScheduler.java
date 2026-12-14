package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.resource.entity.ResourceSetting;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.ResourceSettingMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 应急资源周期盘点调度：按机构配置的月度/季度周期自动生成盘点单并通知。
 * <p>
 * 调度入口统一由 {@code system.scheduler.ScheduledJobEngine} 按机构触发，本类不再持有 @Scheduled。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ResourceScheduler {

    /** 业务时区：周期判定统一按东八区 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");

    private final ResourceSettingMapper settingMapper;
    private final ResourceWarehouseMapper warehouseMapper;
    private final ResourceMaterialService materialService;
    private final NoticeService noticeService;
    private final TemplateService templateService;
    private final ResourceSupport support;

    /**
     * 兼容旧调用：扫描全部机构（不再自动调度）。仅在周期首日生成，last_check_date 防止重复生成。
     */
    public void scanCycleChecks() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<ResourceSetting> settings = settingMapper.selectList(new LambdaQueryWrapper<ResourceSetting>()
                .ne(ResourceSetting::getCheckCycle, "NONE"));
        for (ResourceSetting setting : settings) {
            try {
                if (!shouldRun(today, setting)) {
                    continue;
                }
                generateForOrg(setting, today);
            } catch (RuntimeException ex) {
                log.warn("资源周期盘点生成失败，orgId={}", setting.getOrgId(), ex);
            }
        }
    }

    /**
     * 按单机构生成周期盘点单，严格限定 org_id。
     *
     * @param orgId 机构ID
     * @return 本次生成的盘点单数
     */
    public int scanCycleChecksForOrg(Long orgId) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<ResourceSetting> settings = settingMapper.selectList(new LambdaQueryWrapper<ResourceSetting>()
                .eq(ResourceSetting::getOrgId, orgId)
                .ne(ResourceSetting::getCheckCycle, "NONE"));
        int count = 0;
        for (ResourceSetting setting : settings) {
            try {
                if (!shouldRun(today, setting)) {
                    continue;
                }
                count += generateForOrg(setting, today);
            } catch (RuntimeException ex) {
                log.warn("资源周期盘点生成失败，orgId={}", setting.getOrgId(), ex);
            }
        }
        return count;
    }

    private int generateForOrg(ResourceSetting setting, LocalDate today) {
        List<ResourceWarehouse> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .eq(ResourceWarehouse::getOrgId, setting.getOrgId())
                .eq(ResourceWarehouse::getStatus, 1));
        int generated = 0;
        for (ResourceWarehouse warehouse : warehouses) {
            // 单仓库异常隔离：某仓库生成失败不应中断其余仓库，也不影响 lastCheckDate 更新
            try {
                String checkNo = materialService.generateCycleCheck(setting.getOrgId(), warehouse.getWarehouseId(),
                        setting.getCheckCycle());
                if (checkNo == null) {
                    continue;
                }
                generated++;
                notifyCheckTask(setting.getOrgId(), warehouse.getWarehouseName(), checkNo);
            } catch (RuntimeException ex) {
                log.warn("资源周期盘点生成失败，orgId={}，warehouseId={}",
                        setting.getOrgId(), warehouse.getWarehouseId(), ex);
            }
        }
        if (generated > 0) {
            setting.setLastCheckDate(today);
            settingMapper.updateById(setting);
            log.info("资源周期盘点已生成，orgId={}，cycle={}", setting.getOrgId(), setting.getCheckCycle());
        }
        return generated;
    }

    private void notifyCheckTask(Long orgId, String warehouseName, String checkNo) {
        Set<Long> receivers = new LinkedHashSet<>(
                noticeService.receiversByPermission(orgId, "resource:check:create"));
        receivers.addAll(noticeService.receiversByPermission(orgId, "resource:check:approve"));
        receivers.remove(null);
        if (receivers.isEmpty()) {
            return;
        }
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(orgId));
        vars.put("warehouseName", warehouseName);
        vars.put("checkNo", checkNo);
        String title = templateService.title(orgId, "RESOURCE_CHECK_TASK", vars);
        String content = templateService.content(orgId, "RESOURCE_CHECK_TASK", vars);
        if (title == null) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode("RESOURCE_CHECK_TASK")
                .orgId(orgId)
                .bizType("RESOURCE_CHECK")
                .bizPath("/resource/materials?tab=check")
                .title(title)
                .content(content)
                .dedupKey("RESOURCE_CHECK_TASK:" + checkNo)
                .receiverIds(new ArrayList<>(receivers))
                .build());
    }

    private boolean shouldRun(LocalDate date, ResourceSetting setting) {
        LocalDate last = setting.getLastCheckDate();
        return switch (setting.getCheckCycle()) {
            case "MONTHLY" -> last == null || last.isBefore(date.withDayOfMonth(1));
            case "QUARTERLY" -> {
                int startMonth = ((date.getMonthValue() - 1) / 3) * 3 + 1;
                LocalDate quarterStart = LocalDate.of(date.getYear(), startMonth, 1);
                yield last == null || last.isBefore(quarterStart);
            }
            default -> false;
        };
    }
}
