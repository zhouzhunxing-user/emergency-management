package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.common.approval.mapper.ApprovalRecordMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 本地审批端口：把审批留痕写入 {@code emg_approval_record}。
 * <p>
 * 未来业务中台上线后新增 {@code MidPlatformApprovalPort} 并切换
 * {@code emergency.approval.provider=midplatform} 即可无缝替换，业务代码不改。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "emergency.approval.provider", havingValue = "local", matchIfMissing = true)
public class LocalApprovalPort implements ApprovalPort {

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int BIZ_TYPE_MAX = 64;
    private static final int BIZ_NO_MAX = 64;
    private static final int BIZ_TITLE_MAX = 200;
    private static final int STATUS_MAX = 32;
    private static final int OPERATOR_MAX = 64;
    private static final int REMARK_MAX = 1000;
    private static final int EXTERNAL_MAX = 128;

    private final ApprovalRecordMapper recordMapper;
    private final SysUserMapper userMapper;

    @Override
    public ApprovalRecord submit(ApprovalCommand cmd) {
        return write(cmd, ApprovalAction.SUBMIT);
    }

    @Override
    public ApprovalRecord approve(ApprovalCommand cmd) {
        return write(cmd, ApprovalAction.APPROVE);
    }

    @Override
    public ApprovalRecord reject(ApprovalCommand cmd) {
        return write(cmd, ApprovalAction.REJECT);
    }

    @Override
    public ApprovalRecord withdraw(ApprovalCommand cmd) {
        return write(cmd, ApprovalAction.WITHDRAW);
    }

    @Override
    public ApprovalRecord cancel(ApprovalCommand cmd) {
        return write(cmd, ApprovalAction.CANCEL);
    }

    @Override
    public List<ApprovalRecord> history(String bizType, Long bizId) {
        if (!StringUtils.hasText(bizType) || bizId == null) {
            return List.of();
        }
        return recordMapper.selectList(new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getBizType, bizType.strip().toUpperCase(java.util.Locale.ROOT))
                .eq(ApprovalRecord::getBizId, bizId)
                .orderByAsc(ApprovalRecord::getCreateTime)
                .orderByAsc(ApprovalRecord::getRecordId));
    }

    /**
     * 统一写审批流水：入参校验 + 操作人补全 + 列宽截断。
     *
     * @param cmd    审批动作入参
     * @param action 审批动作
     * @return 已落库的审批记录
     */
    private ApprovalRecord write(ApprovalCommand cmd, ApprovalAction action) {
        if (cmd == null || cmd.getOrgId() == null || !StringUtils.hasText(cmd.getBizType())
                || cmd.getBizId() == null) {
            throw new ServiceException("审批留痕缺少机构、业务类型或业务ID");
        }
        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(cmd.getInstanceId());
        record.setStepNo(cmd.getStepNo());
        record.setNodeName(truncate(cmd.getNodeName(), 64));
        record.setOrgId(cmd.getOrgId());
        record.setBizType(truncate(cmd.getBizType().strip().toUpperCase(java.util.Locale.ROOT), BIZ_TYPE_MAX));
        record.setBizId(cmd.getBizId());
        record.setBizNo(truncate(cmd.getBizNo(), BIZ_NO_MAX));
        record.setBizTitle(truncate(cmd.getBizTitle(), BIZ_TITLE_MAX));
        record.setExternalInstanceId(truncate(cmd.getExternalInstanceId(), EXTERNAL_MAX));
        record.setAction(action.name());
        record.setFromStatus(truncate(cmd.getFromStatus(), STATUS_MAX));
        record.setToStatus(truncate(StringUtils.hasText(cmd.getToStatus()) ? cmd.getToStatus() : "PENDING",
                STATUS_MAX));
        Long operatorId = cmd.getOperatorId() != null ? cmd.getOperatorId()
                : SecurityUtils.getCurrentUserId().orElse(null);
        record.setOperatorId(operatorId);
        record.setOperatorName(truncate(resolveOperatorName(cmd.getOperatorName(), operatorId), OPERATOR_MAX));
        record.setRemark(truncate(cmd.getRemark(), REMARK_MAX));
        record.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        recordMapper.insert(record);
        log.debug("审批留痕：bizType={}，bizId={}，action={}，{}→{}", record.getBizType(), record.getBizId(),
                record.getAction(), record.getFromStatus(), record.getToStatus());
        return record;
    }

    /**
     * 操作人姓名优先用入参，缺失时回查当前用户，避免留痕出现空操作人。
     *
     * @param givenName 入参姓名
     * @param userId    操作人ID
     * @return 操作人姓名
     */
    private String resolveOperatorName(String givenName, Long userId) {
        if (StringUtils.hasText(givenName)) {
            return givenName.strip();
        }
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getNickName();
    }

    /**
     * 按列宽安全截断，避免严格模式超长直接 500。
     *
     * @param text  原文
     * @param limit 上限
     * @return 截断后的文本
     */
    private String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        String value = text.strip();
        return value.length() <= limit ? value : value.substring(0, limit);
    }
}
