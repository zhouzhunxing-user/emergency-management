package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutySchedule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyScheduleLog;
import com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot;
import com.jtzn.emergency.duty.entity.DutyScheduleShift;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleLogMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMemberSnapshotMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.mapper.DutySpecialDateMapper;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleAdjustRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyMyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleLedgerVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleSuggestVO;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.support.DutyNoticeMessage;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 值班排班服务层单测：覆盖历史锁定、版本与流水、跨月承接、发布快照与台账口径。
 */
class DutyScheduleServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Long ORG_ID = 1L;
    private static final Long OPERATOR_ID = 9L;

    private final DutyGroupMapper groupMapper = mock(DutyGroupMapper.class);
    private final DutyGroupMemberMapper groupMemberMapper = mock(DutyGroupMemberMapper.class);
    private final DutyScheduleMapper scheduleMapper = mock(DutyScheduleMapper.class);
    private final DutyScheduleCellMapper scheduleCellMapper = mock(DutyScheduleCellMapper.class);
    private final DutyScheduleShiftMapper scheduleShiftMapper = mock(DutyScheduleShiftMapper.class);
    private final DutyShiftMapper shiftMapper = mock(DutyShiftMapper.class);
    private final DutyScheduleMemberSnapshotMapper snapshotMapper = mock(DutyScheduleMemberSnapshotMapper.class);
    private final DutyScheduleLogMapper scheduleLogMapper = mock(DutyScheduleLogMapper.class);
    private final DutySpecialDateMapper specialDateMapper = mock(DutySpecialDateMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysOrgMapper orgMapper = mock(SysOrgMapper.class);
    private final DutyAttendanceApplicationMapper applicationMapper = mock(DutyAttendanceApplicationMapper.class);
    private final DutyConfigService dutyConfigService = mock(DutyConfigService.class);
    private final DutyNoticeService noticeService = mock(DutyNoticeService.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);

    private MockedStatic<SecurityUtils> security;
    private DutyScheduleServiceImpl service;

    /**
     * 单测不启动 MyBatis，需要手动登记实体的列缓存，
     * 否则 {@code LambdaQueryWrapper.select(...)} 在解析列名时会抛「can not find lambda cache」。
     */
    @BeforeAll
    static void initLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, DutyAttendanceApplication.class);
        TableInfoHelper.initTableInfo(assistant, DutySchedule.class);
        TableInfoHelper.initTableInfo(assistant, DutyScheduleCell.class);
        TableInfoHelper.initTableInfo(assistant, DutyScheduleMemberSnapshot.class);
        TableInfoHelper.initTableInfo(assistant, DutyGroup.class);
        TableInfoHelper.initTableInfo(assistant, DutyShift.class);
    }

    @BeforeEach
    void setUp() {
        service = new DutyScheduleServiceImpl(groupMapper, groupMemberMapper, scheduleMapper, scheduleCellMapper,
                scheduleShiftMapper, shiftMapper, snapshotMapper, scheduleLogMapper, specialDateMapper, userMapper,
                orgMapper, applicationMapper, dutyConfigService, noticeService, jdbc);
        security = mockStatic(SecurityUtils.class);
        security.when(SecurityUtils::getCurrentOrgId).thenReturn(Optional.of(ORG_ID));
        security.when(SecurityUtils::getCurrentUserId).thenReturn(Optional.of(OPERATOR_ID));
        security.when(SecurityUtils::getCurrentIncludeChildren).thenReturn(Optional.of(false));
        when(orgMapper.lockDutyConfiguration(ORG_ID)).thenReturn(ORG_ID);
        when(scheduleMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(applicationMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(specialDateMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(groupMemberMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(snapshotMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(snapshotMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectById(any())).thenReturn(user(OPERATOR_ID, "张三"));
    }

    @AfterEach
    void tearDown() {
        security.close();
    }

    // ---------------------------------------------------------------- 版本与流水

    @Test
    void publishStartsAtVersionOneAndIncrementsAfterWithdraw() {
        YearMonth month = YearMonth.now(ZONE).plusMonths(1);
        DutySchedule schedule = schedule(100L, month, "DRAFT", 1, 0, null);
        when(scheduleMapper.selectById(100L)).thenReturn(schedule);
        stubSingleShiftMonth(month, 100L, 1L);
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(group(1, "监控一组", OPERATOR_ID))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(user(OPERATOR_ID, "张三"))));
        when(snapshotMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                snapshot(100L, 1L, "监控一组", OPERATOR_ID, "张三", 1))));

        service.publish(100L);

        assertThat(schedule.getStatus()).isEqualTo("PUBLISHED");
        assertThat(schedule.getVersion()).isEqualTo(1);
        assertThat(schedule.getPublishTime()).isNotNull();

        service.withdraw(100L);
        assertThat(schedule.getStatus()).isEqualTo("DRAFT");

        service.publish(100L);
        assertThat(schedule.getVersion()).isEqualTo(2);

        ArgumentCaptor<DutyScheduleLog> logs = ArgumentCaptor.forClass(DutyScheduleLog.class);
        verify(scheduleLogMapper, times(3)).insert(logs.capture());
        assertThat(logs.getAllValues()).extracting(DutyScheduleLog::getAction)
                .containsExactly("PUBLISH", "WITHDRAW", "PUBLISH");
        assertThat(logs.getAllValues()).extracting(DutyScheduleLog::getVersion).containsExactly(1, 1, 2);

        ArgumentCaptor<DutyNoticeMessage> notices = ArgumentCaptor.forClass(DutyNoticeMessage.class);
        verify(noticeService, times(2)).push(notices.capture());
        assertThat(notices.getAllValues().get(0).getTitle()).contains("v1");
        assertThat(notices.getAllValues().get(1).getTitle()).contains("v2");
        assertThat(notices.getAllValues().get(0).getBizPath()).isEqualTo("/duty/schedule?month=" + month + "&tab=my");
    }

    // ---------------------------------------------------------------- 临时调班

    @Test
    void adjustLocksPastDatesAndKeepsPublishedStateWithLog() {
        YearMonth month = YearMonth.now(ZONE).plusMonths(1);
        DutySchedule schedule = schedule(100L, month, "PUBLISHED", 1, 0, LocalDateTime.now(ZONE).minusDays(3));
        when(scheduleMapper.selectById(100L)).thenReturn(schedule);
        stubSingleShiftMonth(month, 100L, 1L);

        DutyGroup first = group(1, "监控一组", 7L);
        DutyGroup second = group(2, "监控二组", 8L);
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(first, second)));
        when(groupMapper.selectById(1L)).thenReturn(first);
        when(groupMapper.selectById(2L)).thenReturn(second);
        when(shiftMapper.selectById(1L)).thenReturn(shift(1, "白班", "08:00", "16:00", 0));
        when(groupMemberMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                member(1L, 7L), member(2L, 8L))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(
                user(7L, "张三"), user(8L, "李四"))));

        DutyScheduleAdjustRequest past = adjustRequest(LocalDate.now(ZONE).minusDays(1), 1L, 2L, "临时顶班");
        assertThatThrownBy(() -> service.adjust(100L, past))
                .isInstanceOf(ServiceException.class)
                .hasMessageContaining("锁定");

        DutyScheduleAdjustRequest request = adjustRequest(month.atDay(1), 1L, 2L, "组长出差临时互换");
        service.adjust(100L, request);

        // 已发布排班调班不退草稿，版本与调班次数递增
        assertThat(schedule.getStatus()).isEqualTo("PUBLISHED");
        assertThat(schedule.getVersion()).isEqualTo(2);
        assertThat(schedule.getChangeCount()).isEqualTo(1);

        ArgumentCaptor<DutyScheduleLog> logs = ArgumentCaptor.forClass(DutyScheduleLog.class);
        verify(scheduleLogMapper).insert(logs.capture());
        DutyScheduleLog log = logs.getValue();
        assertThat(log.getAction()).isEqualTo("ADJUST");
        assertThat(log.getVersion()).isEqualTo(2);
        assertThat(log.getBeforeGroupId()).isEqualTo(1L);
        assertThat(log.getAfterGroupId()).isEqualTo(2L);
        assertThat(log.getReason()).isEqualTo("组长出差临时互换");
        verify(scheduleCellMapper).updateById(any(DutyScheduleCell.class));
    }

    // ---------------------------------------------------------------- 跨月承接

    @Test
    void suggestGenerateRestoresConfiguredGroupOrderAndOffset() {
        YearMonth target = YearMonth.of(2027, 3);
        YearMonth previous = target.minusMonths(1);
        DutySchedule previousSchedule = schedule(200L, previous, "PUBLISHED", 1, 0,
                LocalDateTime.of(2027, 2, 1, 9, 0));
        previousSchedule.setGenerateConfig("{\"template\":\"FOUR_THREE\",\"shiftIds\":[1,2,3],"
                + "\"groupIds\":[3,1,2,4],\"daysPerTurn\":2,\"direction\":\"FORWARD\",\"initialTurnOffset\":0}");
        when(scheduleMapper.selectOne(any())).thenReturn(null, previousSchedule);

        List<DutyShift> shifts = List.of(
                shift(1, "白班", "08:00", "16:00", 0),
                shift(2, "中班", "16:00", "00:00", 1),
                shift(3, "夜班", "00:00", "08:00", 2));
        when(shiftMapper.selectList(any())).thenReturn(new ArrayList<>(shifts));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(shifts));
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                scheduleShift(200L, 1L, 0), scheduleShift(200L, 2L, 1), scheduleShift(200L, 3L, 2))));
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                group(1, "监控一组", 7L), group(2, "监控二组", 8L),
                group(3, "监控三组", 11L), group(4, "监控四组", 12L))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(
                user(7L, "张三"), user(8L, "李四"), user(11L, "王五"), user(12L, "赵六"))));

        LocalDate end = previous.atEndOfMonth();
        // 月末最后一天与前一天图案不同，尾部连值仅 1 天，故应继承 1 天偏移
        stubCells(List.of(
                cell(200L, end.minusDays(1), 1, 2), cell(200L, end.minusDays(1), 2, 3),
                cell(200L, end.minusDays(1), 3, 4),
                cell(200L, end, 1, 2), cell(200L, end, 2, 3), cell(200L, end, 3, 1)));

        DutyScheduleSuggestVO suggest = service.suggestGenerate(target.toString());

        assertThat(suggest.isInheritedFromPrevious()).isTrue();
        // 自定义班组顺序必须按上月生成参数还原，而不是按班组配置顺序
        assertThat(suggest.getGroupIds()).containsExactly(3L, 1L, 2L, 4L);
        assertThat(suggest.getTemplate()).isEqualTo("FOUR_THREE");
        assertThat(suggest.getDaysPerTurn()).isEqualTo(2);
        assertThat(suggest.getDirection()).isEqualTo("FORWARD");
        assertThat(suggest.getInitialTurnOffset()).isEqualTo(1);
        // 锚点为物理时间轴第一列（夜班 00:00 起），月末由监控一组值守
        assertThat(suggest.getStartShiftId()).isEqualTo(3L);
        assertThat(suggest.getStartGroupId()).isEqualTo(1L);
        assertThat(suggest.getPreviousSummary()).contains("监控一组").contains("第 1 天");
    }

    @Test
    void suggestGenerateFallsBackToBackwardWhenGroupsNotMoreThanShifts() {
        YearMonth target = YearMonth.of(2027, 5);
        YearMonth previous = target.minusMonths(1);
        DutySchedule previousSchedule = schedule(300L, previous, "PUBLISHED", 1, 0,
                LocalDateTime.of(2027, 4, 1, 9, 0));
        when(scheduleMapper.selectOne(any())).thenReturn(null, previousSchedule);

        List<DutyShift> shifts = List.of(
                shift(1, "白班", "08:00", "16:00", 0),
                shift(2, "中班", "16:00", "00:00", 1),
                shift(3, "夜班", "00:00", "08:00", 2));
        when(shiftMapper.selectList(any())).thenReturn(new ArrayList<>(shifts));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(shifts));
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                scheduleShift(300L, 1L, 0), scheduleShift(300L, 2L, 1), scheduleShift(300L, 3L, 2))));
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                group(1, "监控一组", 7L), group(2, "监控二组", 8L), group(3, "监控三组", 11L))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(
                user(7L, "张三"), user(8L, "李四"), user(11L, "王五"))));

        List<DutyScheduleCell> cells = new ArrayList<>();
        for (int day = 1; day <= previous.lengthOfMonth(); day++) {
            LocalDate date = previous.atDay(day);
            cells.add(cell(300L, date, 1, 1));
            cells.add(cell(300L, date, 2, 2));
            cells.add(cell(300L, date, 3, 3));
        }
        stubCells(cells);

        DutyScheduleSuggestVO suggest = service.suggestGenerate(target.toString());

        // 3 班 3 组无轮休组，正轮会 0h 连轴转，必须回退为倒轮
        assertThat(suggest.getDirection()).isEqualTo("BACKWARD");
        assertThat(suggest.getGroupIds()).containsExactly(1L, 2L, 3L);
        assertThat(suggest.getStartShiftId()).isEqualTo(3L);
        // 整月同图案说明月末已值满一轮，起始班组倒轮前进一组（夜班由三组交回一组）
        assertThat(suggest.getInitialTurnOffset()).isZero();
        assertThat(suggest.getStartGroupId()).isEqualTo(1L);
    }

    // ---------------------------------------------------------------- 我的值班

    @Test
    void myScheduleAggregatesOwnShiftsFromPublishedSnapshot() {
        YearMonth month = YearMonth.of(2027, 6);
        DutySchedule schedule = schedule(400L, month, "PUBLISHED", 2, 0, LocalDateTime.of(2027, 5, 28, 10, 0));
        when(scheduleMapper.selectOne(any())).thenReturn(schedule);
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(scheduleShift(400L, 1L, 0))));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(
                List.of(shift(1, "白班", "08:00", "16:00", 0))));
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(group(1, "监控一组", OPERATOR_ID))));
        when(snapshotMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                snapshot(400L, 1L, "监控一组", OPERATOR_ID, "张三", 1),
                snapshot(400L, 1L, "监控一组", 10L, "李四", 0))));
        stubCells(List.of(
                cell(400L, month.atDay(1), 1, 1),
                cell(400L, month.atDay(3), 1, 1),
                cell(400L, month.atDay(5), 1, 1)));

        DutyMyScheduleVO my = service.my(month.toString());

        assertThat(my.isPublished()).isTrue();
        assertThat(my.getVersion()).isEqualTo(2);
        assertThat(my.getTotalShifts()).isEqualTo(3);
        assertThat(my.getShiftCounts()).containsEntry("白班", 3);
        assertThat(my.getItems()).extracting(DutyMyScheduleVO.MyShiftItem::getDutyDate)
                .containsExactly(month.atDay(1), month.atDay(3), month.atDay(5));
        assertThat(my.getItems()).allSatisfy(item -> {
            assertThat(item.getGroupName()).isEqualTo("监控一组");
            assertThat(item.isLeader()).isTrue();
            assertThat(item.getTeammates()).containsExactly("李四");
            assertThat(item.isOnLeave()).isFalse();
            assertThat(item.getShiftTime()).isEqualTo("08:00-16:00");
        });
    }

    @Test
    void myScheduleReturnsEmptyWhenMonthNotPublished() {
        YearMonth month = YearMonth.of(2027, 7);
        when(scheduleMapper.selectOne(any())).thenReturn(schedule(500L, month, "DRAFT", 1, 0, null));

        DutyMyScheduleVO my = service.my(month.toString());

        assertThat(my.isPublished()).isFalse();
        assertThat(my.getItems()).isEmpty();
        assertThat(my.getShiftCounts()).isEmpty();
    }

    // ---------------------------------------------------------------- 排班台账

    @Test
    void ledgerFiltersGroupStatsAndAlignsAssessmentCaliber() {
        YearMonth month = YearMonth.of(2027, 2);
        DutySchedule schedule = schedule(600L, month, "PUBLISHED", 1, 3, LocalDateTime.of(2027, 1, 28, 10, 0));
        when(scheduleMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(schedule)));
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(scheduleShift(600L, 1L, 0))));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(
                List.of(shift(1, "白班", "08:00", "16:00", 0))));
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                group(1, "监控一组", 7L), group(2, "监控二组", 8L))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(
                user(7L, "张三"), user(8L, "李四"))));
        when(snapshotMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                snapshot(600L, 1L, "监控一组", 7L, "张三", 1),
                snapshot(600L, 2L, "监控二组", 8L, "李四", 1))));
        stubCells(List.of(
                cell(600L, month.atDay(1), 1, 1),
                cell(600L, month.atDay(2), 1, 1),
                cell(600L, month.atDay(3), 1, 2)));
        when(jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(0L);
        when(jdbc.queryForMap(anyString(), any(MapSqlParameterSource.class)))
                .thenReturn(Map.of("total", 4L, "normal", 3L));

        DutyScheduleLedgerVO ledger = service.ledger(2027, null, 1L, null);

        assertThat(ledger.getMonths()).hasSize(1);
        DutyScheduleLedgerVO.MonthRow row = ledger.getMonths().get(0);
        assertThat(row.getRequiredSlots()).isEqualTo(month.lengthOfMonth());
        assertThat(row.getAssignedSlots()).isEqualTo(3);
        // 只统计命中筛选的班组，未命中班组不再计入
        assertThat(row.getMyOrFilteredSlots()).isEqualTo(2);
        assertThat(row.getAttendanceNormalRate()).isEqualByComparingTo("75.0");
        assertThat(ledger.getGroupStats()).hasSize(1);
        assertThat(ledger.getGroupStats().get(0).getGroupId()).isEqualTo(1L);
        assertThat(ledger.getGroupStats().get(0).getTotalDays()).isEqualTo(2);
        assertThat(ledger.getGroupStats().get(0).getRestDays()).isEqualTo(month.lengthOfMonth() - 2);

        // 考勤正常率与考核模块同口径：排除请假，补签与申诉通过计入正常
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForMap(sql.capture(), any(MapSqlParameterSource.class));
        assertThat(sql.getValue())
                .contains("attendance_status IN ('NORMAL','LATE','EARLY','ABSENT')")
                .contains("makeup_flag=1")
                .contains("appeal_passed=1");
    }

    @Test
    void ledgerSkipsMonthsWithoutMatchingGroup() {
        YearMonth month = YearMonth.of(2027, 2);
        DutySchedule schedule = schedule(600L, month, "PUBLISHED", 1, 0, LocalDateTime.of(2027, 1, 28, 10, 0));
        when(scheduleMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(schedule)));
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(scheduleShift(600L, 1L, 0))));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(
                List.of(shift(1, "白班", "08:00", "16:00", 0))));
        when(groupMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                group(1, "监控一组", 7L), group(2, "监控二组", 8L))));
        when(userMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(
                user(7L, "张三"), user(8L, "李四"))));
        when(snapshotMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(
                snapshot(600L, 1L, "监控一组", 7L, "张三", 1))));
        stubCells(List.of(cell(600L, month.atDay(1), 1, 1)));
        when(jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(0L);
        when(jdbc.queryForMap(anyString(), any(MapSqlParameterSource.class))).thenReturn(Map.of("total", 0L));

        DutyScheduleLedgerVO ledger = service.ledger(2027, null, 2L, null);

        assertThat(ledger.getMonths()).isEmpty();
        assertThat(ledger.getGroupStats()).isEmpty();
        assertThat(ledger.getSummary().getTotalMonths()).isZero();
    }

    // ---------------------------------------------------------------- 夹具

    private void stubCells(List<DutyScheduleCell> cells) {
        when(scheduleCellMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(cells));
    }

    /** 整月单班次、单班组全覆盖，用于发布与调班场景。 */
    private void stubSingleShiftMonth(YearMonth month, Long scheduleId, Long groupId) {
        List<DutyScheduleCell> cells = new ArrayList<>();
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            cells.add(cell(scheduleId, month.atDay(day), 1L, groupId));
        }
        stubCells(cells);
        when(scheduleShiftMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(scheduleShift(scheduleId, 1L, 0))));
        when(shiftMapper.selectBatchIds(any())).thenReturn(new ArrayList<>(
                List.of(shift(1, "白班", "08:00", "16:00", 0))));
    }

    private DutySchedule schedule(Long scheduleId, YearMonth month, String status, Integer version,
            Integer changeCount, LocalDateTime publishTime) {
        DutySchedule schedule = new DutySchedule();
        schedule.setScheduleId(scheduleId);
        schedule.setOrgId(ORG_ID);
        schedule.setScheduleMonth(month.toString());
        schedule.setStatus(status);
        schedule.setVersion(version);
        schedule.setChangeCount(changeCount);
        schedule.setPublishTime(publishTime);
        schedule.setPublishBy(publishTime == null ? null : OPERATOR_ID);
        return schedule;
    }

    private DutyShift shift(long shiftId, String name, String start, String end, int sortOrder) {
        DutyShift shift = new DutyShift();
        shift.setShiftId(shiftId);
        shift.setOrgId(ORG_ID);
        shift.setShiftName(name);
        shift.setStartTime(LocalTime.parse(start));
        shift.setEndTime(LocalTime.parse(end));
        shift.setCrossDay(LocalTime.parse(end).isBefore(LocalTime.parse(start)) ? 1 : 0);
        shift.setSortOrder(sortOrder);
        shift.setStatus(1);
        return shift;
    }

    private DutyGroup group(long groupId, String name, Long leaderId) {
        DutyGroup group = new DutyGroup();
        group.setGroupId(groupId);
        group.setOrgId(ORG_ID);
        group.setGroupName(name);
        group.setLeaderId(leaderId);
        group.setSortOrder((int) groupId);
        group.setStatus(1);
        return group;
    }

    private DutyGroupMember member(long groupId, long userId) {
        DutyGroupMember member = new DutyGroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        member.setSortOrder(0);
        return member;
    }

    private SysUser user(long userId, String nickName) {
        SysUser user = new SysUser();
        user.setUserId(userId);
        user.setOrgId(ORG_ID);
        user.setNickName(nickName);
        user.setStatus(1);
        return user;
    }

    private DutyScheduleCell cell(long scheduleId, LocalDate date, long shiftId, long groupId) {
        DutyScheduleCell cell = new DutyScheduleCell();
        cell.setCellId(scheduleId * 1000 + date.getDayOfMonth() * 10 + shiftId);
        cell.setScheduleId(scheduleId);
        cell.setDutyDate(date);
        cell.setShiftId(shiftId);
        cell.setGroupId(groupId);
        return cell;
    }

    private DutyScheduleShift scheduleShift(long scheduleId, long shiftId, int sortOrder) {
        DutyScheduleShift row = new DutyScheduleShift();
        row.setScheduleId(scheduleId);
        row.setShiftId(shiftId);
        row.setSortOrder(sortOrder);
        return row;
    }

    private DutyScheduleMemberSnapshot snapshot(long scheduleId, long groupId, String groupName,
            long userId, String nickName, int isLeader) {
        DutyScheduleMemberSnapshot row = new DutyScheduleMemberSnapshot();
        row.setScheduleId(scheduleId);
        row.setOrgId(ORG_ID);
        row.setGroupId(groupId);
        row.setGroupName(groupName);
        row.setUserId(userId);
        row.setNickName(nickName);
        row.setIsLeader(isLeader);
        row.setSortOrder(0);
        return row;
    }

    private DutyScheduleAdjustRequest adjustRequest(LocalDate date, Long shiftId, Long groupId, String reason) {
        DutyScheduleAdjustRequest request = new DutyScheduleAdjustRequest();
        request.setDutyDate(date);
        request.setShiftId(shiftId);
        request.setGroupId(groupId);
        request.setReason(reason);
        return request;
    }
}
