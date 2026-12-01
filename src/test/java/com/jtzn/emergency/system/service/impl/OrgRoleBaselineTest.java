package com.jtzn.emergency.system.service.impl;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 机构默认角色基线：用一组覆盖关键边界的权限码校验三种角色的口径。
 */
class OrgRoleBaselineTest {

    private static final List<String> SAMPLE = List.of(
            "emg:dashboard:view",
            "emg:duty:schedule:list", "emg:duty:schedule:leader", "emg:duty:schedule:publish",
            "emg:duty:record:create", "emg:duty:record:archive", "emg:duty:record:attachment",
            "emg:duty:attendance:sync-log", "emg:duty:attendance:apply", "emg:duty:attendance:approve",
            "emg:duty:handover:list", "emg:duty:handover:create", "emg:duty:handover:sign",
            "emg:duty:handover:review", "emg:duty:handover:assign", "emg:duty:handover:delete",
            "emg:duty:handover:export",
            "emg:config:view", "emg:config:duty:shift:edit",
            "sys:system:view", "sys:user:list", "sys:user:create", "sys:audit:list", "sys:audit:export",
            "sys:audit:archive", "sys:menu:delete");

    @Test
    void baselineDefinesExactlyThreeRolesInOrder() {
        assertThat(OrgRoleBaseline.ROLES).extracting(OrgRoleBaseline.Role::code).containsExactly(
                "BUSINESS_ADMIN", "DUTY_LEADER", "DUTY_OPERATOR");
        assertThat(OrgRoleBaseline.ROLES).extracting(OrgRoleBaseline.Role::nameSuffix)
                .containsExactly("管理员", "值班长", "值班员");
    }

    @Test
    void adminSeesHandoverButOnlyLeadersHandleIt() {
        List<String> granted = granted(OrgRoleBaseline.BUSINESS_ADMIN);
        assertThat(granted).containsExactlyInAnyOrder(
                "emg:dashboard:view",
                "emg:duty:schedule:list", "emg:duty:schedule:leader", "emg:duty:schedule:publish",
                "emg:duty:record:create", "emg:duty:record:archive", "emg:duty:record:attachment",
                "emg:duty:attendance:apply", "emg:duty:attendance:approve",
                "emg:duty:handover:list", "emg:duty:handover:export", "emg:duty:handover:review",
                "emg:config:view", "emg:config:duty:shift:edit",
                "sys:system:view", "sys:user:list", "sys:user:create", "sys:audit:list", "sys:audit:export",
                "sys:audit:archive", "sys:menu:delete");
        assertThat(granted).doesNotContain(
                "emg:duty:handover:create", "emg:duty:handover:sign",
                "emg:duty:handover:assign", "emg:duty:handover:delete",
                "emg:duty:attendance:sync-log");
    }

    @Test
    void leaderRunsTheShiftButDoesNotPublishSchedule() {
        List<String> granted = granted(OrgRoleBaseline.DUTY_LEADER);
        assertThat(granted).contains(
                "emg:dashboard:view", "emg:duty:schedule:leader", "emg:duty:record:create", "emg:duty:record:attachment",
                "emg:duty:handover:sign", "emg:duty:attendance:approve",
                "sys:system:view", "sys:audit:export");
        assertThat(granted).doesNotContain(
                "emg:duty:schedule:publish", "emg:config:view", "sys:user:list", "sys:audit:archive",
                "emg:duty:attendance:sync-log", "emg:duty:handover:review");
    }

    @Test
    void operatorSeesScheduleAndHandoverButCannotSignOrApprove() {
        List<String> granted = granted(OrgRoleBaseline.DUTY_OPERATOR);
        assertThat(granted).contains(
                "emg:dashboard:view", "emg:duty:schedule:list", "emg:duty:handover:list", "emg:duty:record:create");
        assertThat(granted).doesNotContain(
                "emg:duty:handover:create", "emg:duty:handover:sign", "emg:duty:record:archive",
                "emg:duty:schedule:leader", "emg:duty:attendance:approve", "sys:system:view");
    }

    private List<String> granted(String roleCode) {
        OrgRoleBaseline.Role role = OrgRoleBaseline.ROLES.stream()
                .filter(r -> r.code().equals(roleCode))
                .findFirst()
                .orElseThrow();
        return SAMPLE.stream().filter(role.perms()).toList();
    }
}
