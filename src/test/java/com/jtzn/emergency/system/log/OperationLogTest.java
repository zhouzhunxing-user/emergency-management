package com.jtzn.emergency.system.log;

import com.jtzn.emergency.system.mapper.SysOperationLogMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OperationLogTest {

    @Test
    void tracksIntentionalReadsButSkipsTechnicalAndPublicTraffic() {
        var routes = new OperationLogRouteResolver();
        assertTrue(routes.shouldLog("GET", "/emgDutySchedule"));
        assertTrue(routes.shouldLog("POST", "/emgDutyRecord/page"));
        assertEquals("访问", routes.actionOf("GET", "/emgDutyComplaint/42"));
        assertEquals("下载附件", routes.actionOf("GET", "/emgDutyHandover/attachment/42/download"));
        assertEquals("重置密码", routes.actionOf("POST", "/sys/user/42/reset-password"));
        assertFalse(routes.shouldLog("GET", "/emgDutySchedule/meta"));
        assertFalse(routes.shouldLog("POST", "/sys/audit/page"));
        assertFalse(routes.shouldLog("POST", "/sys/auth/login"));
        assertFalse(routes.shouldLog("POST", "/open/complaints/progress"));
    }

    @Test
    void scheduledArchivingUsesBoundedBatchesAndConsistentCutoff() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        when(mapper.archiveExpired(any(), any(), eq(500))).thenAnswer(invocation -> {
            LocalDateTime cutoff = invocation.getArgument(0);
            LocalDateTime runTime = invocation.getArgument(1);
            assertEquals(runTime.minusDays(90), cutoff);
            return 500;
        });
        new OperationLogArchiveJob(mapper, true, 90).run();
        verify(mapper, times(10)).archiveExpired(any(), any(), eq(500));
    }

    @Test
    void disabledJobDoesNotTouchDatabaseAndInvalidRetentionFailsFast() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        new OperationLogArchiveJob(mapper, false, 90).run();
        verifyNoInteractions(mapper);
        assertThrows(IllegalArgumentException.class, () -> new OperationLogArchiveJob(mapper, true, 0));
    }
}
