package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.support.DutyNoticeMessage;
import com.jtzn.emergency.resource.entity.ResourceSetting;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.ResourceSettingMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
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
    private final DutyNoticeService noticeService;
    private final TemplateService templateService;
    private final ResourceSupport support;

    /**
     * 每小时检查一次，仅在周期首日生成，last_check_date 防止重复生成。
     */
    @Scheduled(initialDelayString = "${emergency.resource.check.initial-delay-ms:60000}",
            fixedDelayString = "${emergency.resource.check.poll-ms:3600000}")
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

    private void generateForOrg(ResourceSetting setting, LocalDate today) {
        List<ResourceWarehouse> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .eq(ResourceWarehouse::getOrgId, setting.getOrgId())
                .eq(ResourceWarehouse::getStatus, 1));
        boolean generated = false;
        for (ResourceWarehouse warehouse : warehouses) {
            // 单仓库异常隔离：某仓库生成失败不应中断其余仓库，也不影响 lastCheckDate 更新
            try {
                String checkNo = materialService.generateCycleCheck(setting.getOrgId(), warehouse.getWarehouseId(),
                        setting.getCheckCycle());
                if (checkNo == null) {
                    continue;
                }
                generated = true;
                notifyCheckTask(setting.getOrgId(), warehouse.getWarehouseName(), checkNo);
            } catch (RuntimeException ex) {
                log.warn("资源周期盘点生成失败，orgId={}，warehouseId={}",
                        setting.getOrgId(), warehouse.getWarehouseId(), ex);
            }
        }
        if (generated) {
            setting.setLastCheckDate(today);
            settingMapper.updateById(setting);
            log.info("资源周期盘点已生成，orgId={}，cycle={}", setting.getOrgId(), setting.getCheckCycle());
        }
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
        noticeService.push(DutyNoticeMessage.builder()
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
