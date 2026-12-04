package com.jtzn.emergency.common.scope;

import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.OrgScopeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class BizScopeTest {

    private MockedStatic<SecurityUtils> security;
    private OrgScopeService orgScopeService;
    private SysUserRoleMapper userRoleMapper;
    private BizScope bizScope;

    @BeforeEach
    void setUp() {
        security = mockStatic(SecurityUtils.class);
        orgScopeService = mock(OrgScopeService.class);
        userRoleMapper = mock(SysUserRoleMapper.class);
        bizScope = new BizScope(new OrgDataScope(orgScopeService, userRoleMapper), orgScopeService);
    }

    @AfterEach
    void tearDown() {
        security.close();
    }

    @Test
    void localViewReadsAndWritesCurrentOrgOnly() {
        login(4L, false);
        when(userRoleMapper.countActiveAdminRoles(100L)).thenReturn(0);

        assertThat(bizScope.readableOrgIds()).containsExactly(4L);
        assertThatCode(() -> bizScope.assertReadable(4L)).doesNotThrowAnyException();
        assertThatCode(bizScope::assertLocalWrite).doesNotThrowAnyException();
        assertThatCode(() -> bizScope.assertWritable(4L)).doesNotThrowAnyException();

        assertThatThrownBy(() -> bizScope.assertReadable(5L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> bizScope.assertWritable(5L)).isInstanceOf(AccessDeniedException.class);
        assertThat(bizScope.isPlatformAdmin()).isFalse();
    }

    @Test
    void includeChildrenViewIsReadOnlyAndCanReadDescendants() {
        login(4L, true);
        when(userRoleMapper.countActiveAdminRoles(100L)).thenReturn(0);
        when(orgScopeService.getOrgAndDescendantIds(4L)).thenReturn(Set.of(4L, 5L));

        assertThat(bizScope.readableOrgIds()).containsExactlyInAnyOrder(4L, 5L);
        assertThatCode(() -> bizScope.assertReadable(5L)).doesNotThrowAnyException();
        assertThatThrownBy(bizScope::assertLocalWrite)
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("只读");
    }

    @Test
    void platformAdminIsStillLimitedToCurrentSessionOrg() {
        login(4L, false);
        when(userRoleMapper.countActiveAdminRoles(100L)).thenReturn(1);

        // 业务口径：平台管理员在业务模块同样只看当前会话单位，不再返回 null（否则统计会出全省）
        assertThat(bizScope.readableOrgIds()).containsExactly(4L);
        assertThat(bizScope.isPlatformAdmin()).isTrue();
        assertThatCode(() -> bizScope.assertReadable(99L)).doesNotThrowAnyException();
        assertThatCode(() -> bizScope.assertWritable(99L)).doesNotThrowAnyException();
        assertThatCode(bizScope::assertLocalWrite).doesNotThrowAnyException();
    }

    @Test
    void platformAdminWithChildrenCoversDescendantsOnly() {
        login(4L, true);
        when(userRoleMapper.countActiveAdminRoles(100L)).thenReturn(1);
        when(orgScopeService.getOrgAndDescendantIds(4L)).thenReturn(Set.of(4L, 5L, 6L));

        assertThat(bizScope.readableOrgIds()).containsExactlyInAnyOrder(4L, 5L, 6L);
    }

    private void login(Long orgId, boolean includeChildren) {
        security.when(SecurityUtils::getCurrentOrgId).thenReturn(Optional.of(orgId));
        security.when(SecurityUtils::getCurrentIncludeChildren).thenReturn(Optional.of(includeChildren));
        security.when(SecurityUtils::getCurrentUserId).thenReturn(Optional.of(100L));
    }
}
