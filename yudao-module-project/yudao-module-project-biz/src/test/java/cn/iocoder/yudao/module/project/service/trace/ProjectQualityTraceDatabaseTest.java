package cn.iocoder.yudao.module.project.service.trace;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceEventDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@Import({ProjectQualityTraceServiceImpl.class, ProjectDataPermissionConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class, YudaoDataPermissionAutoConfiguration.class})
@EnabledIfEnvironmentVariable(named = "HANDOVER_JDBC_URL",
        matches = "jdbc:mysql://host\\.docker\\.internal:[0-9]+/ruoyi-vue-pro\\?.*")
@EnabledIfEnvironmentVariable(named = "HANDOVER_DB_USERNAME", matches = "root")
@EnabledIfEnvironmentVariable(named = "HANDOVER_DB_PASSWORD", matches = "trace-verify-[0-9a-f]{12}")
@EnabledIfEnvironmentVariable(named = "QUALITY_TRACE_ISOLATED_DB", matches = "true")
class ProjectQualityTraceDatabaseTest extends BaseDbUnitTest {

    private static final Long LOGIN_USER_ID = 900L;
    private static final Long VISIBLE_PROJECT_ID = 1001L;
    private static final Long FORBIDDEN_PROJECT_ID = 1002L;
    private static final Long DISTRACTOR_PROJECT_ID = 1003L;
    private static final Long PROCESS_TASK_ID = 1101L;
    private static final Long NEXT_PROCESS_TASK_ID = 1102L;
    private static final Long FORBIDDEN_PROCESS_TASK_ID = 1199L;

    @Resource
    private ProjectQualityTraceService traceService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectProductOutboundItemMapper projectProductOutboundItemMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    private JdbcTemplate jdbcTemplate;
    @Resource
    private DataSource dataSource;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;

    @MockBean
    private PermissionCommonApi permissionApi;

    @BeforeEach
    void setUpPermission() {
        jdbcTemplate = new JdbcTemplate(dataSource);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        when(permissionApi.getDeptDataPermission(eq(LOGIN_USER_ID))).thenReturn(new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L)).setSelf(false));
    }

    @AfterEach
    void clearPermission() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldQueryRealMultiRoundPartialHistoryAndRejectForbiddenProject() {
        insertProjects();
        insertProcessFacts();
        insertQualityFacts();
        insertFulfillmentFacts();

        assertRawRelations();
        assertEntry(ProjectQualityTraceQueryDTO.builder().projectId(VISIBLE_PROJECT_ID).build());
        assertEntry(ProjectQualityTraceQueryDTO.builder().productName("Trace Pump").build());
        assertEntry(ProjectQualityTraceQueryDTO.builder().acceptanceNo("TRACE-ACC-1").build());
        assertEntry(ProjectQualityTraceQueryDTO.builder().customerName("Trace Customer").build());
        assertEntry(ProjectQualityTraceQueryDTO.builder().processTaskId(PROCESS_TASK_ID).build());
        assertEquals(0L, traceService.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().productName("Missing Product").build()).getTotal());
        assertServiceException(() -> traceService.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().projectId(FORBIDDEN_PROJECT_ID).build()), PROJECT_NOT_EXISTS);
        assertServiceException(() -> traceService.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().acceptanceNo("TRACE-FORBIDDEN-ACC").build()),
                PROJECT_NOT_EXISTS);
        assertServiceException(() -> traceService.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().processTaskId(FORBIDDEN_PROCESS_TASK_ID).build()),
                PROJECT_NOT_EXISTS);
    }

    private void assertEntry(ProjectQualityTraceQueryDTO query) {
        PageResult<ProjectQualityTraceResultDTO> page = traceService.queryQualityTrace(query);
        assertEquals(1L, page.getTotal());
        ProjectQualityTraceResultDTO trace = page.getList().get(0);
        assertEquals(VISIBLE_PROJECT_ID, trace.getProjectId());
        assertFalse(trace.getOutboundBatchLinked());
        assertEquals(Arrays.asList("process_task", "process_task", "handover", "acceptance", "rework", "acceptance",
                        "rework", "acceptance", "inbound", "inbound", "inbound", "outbound", "outbound",
                        "signoff", "signoff"),
                trace.getEvents().stream().map(ProjectQualityTraceEventDTO::getEventType)
                        .collect(Collectors.toList()));
        List<ProjectQualityTraceEventDTO> outboundEvents = trace.getEvents().stream()
                .filter(event -> "outbound".equals(event.getEventType())).collect(Collectors.toList());
        assertEquals(Arrays.asList("project_material", "project_material"), outboundEvents.stream()
                .map(ProjectQualityTraceEventDTO::getRelationScope).collect(Collectors.toList()));
        assertEquals(Arrays.asList(PROCESS_TASK_ID, NEXT_PROCESS_TASK_ID), events(trace, "handover").get(0)
                .getProcessTaskIds());
        List<ProjectQualityTraceEventDTO> acceptanceEvents = events(trace, "acceptance");
        assertEquals(Arrays.asList(null, 1201L, 1202L), acceptanceEvents.stream()
                .map(ProjectQualityTraceEventDTO::getSourceAcceptanceId).collect(Collectors.toList()));
        assertEquals(Arrays.asList(null, 1301L, 1302L), acceptanceEvents.stream()
                .map(ProjectQualityTraceEventDTO::getReworkId).collect(Collectors.toList()));
        List<ProjectQualityTraceEventDTO> reworkEvents = events(trace, "rework");
        assertEquals(Arrays.asList(1, 2), reworkEvents.stream()
                .map(ProjectQualityTraceEventDTO::getRoundNo).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1202L, 1203L), reworkEvents.stream()
                .map(ProjectQualityTraceEventDTO::getVerifyAcceptanceId).collect(Collectors.toList()));
        List<ProjectQualityTraceEventDTO> inboundEvents = events(trace, "inbound");
        assertEquals(Arrays.asList(new BigDecimal("40.0000"), new BigDecimal("30.0000"),
                        new BigDecimal("30.0000")), inboundEvents.stream()
                .map(ProjectQualityTraceEventDTO::getQuantity).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1201L, 1202L, 1203L), inboundEvents.stream()
                .map(event -> event.getItems().get(0).getAcceptanceId()).collect(Collectors.toList()));
        assertEquals(Arrays.asList(new BigDecimal("40.0000"), new BigDecimal("30.0000"),
                        new BigDecimal("30.0000")), inboundEvents.stream()
                .map(event -> event.getItems().get(0).getQuantity()).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1501L, 1502L), outboundEvents.stream()
                .map(ProjectQualityTraceEventDTO::getOutboundId).collect(Collectors.toList()));
        assertEquals(Arrays.asList(new BigDecimal("40.0000"), new BigDecimal("60.0000")),
                outboundEvents.stream().map(ProjectQualityTraceEventDTO::getQuantity).collect(Collectors.toList()));
        assertEquals(Arrays.asList(new BigDecimal("40.0000"), new BigDecimal("60.0000")),
                outboundEvents.stream().map(event -> event.getItems().get(0).getQuantity())
                        .collect(Collectors.toList()));
        assertEquals(Arrays.asList(1701L, 1701L), outboundEvents.stream()
                .map(event -> event.getItems().get(0).getMaterialId()).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1501L, 1502L), events(trace, "signoff").stream()
                .map(ProjectQualityTraceEventDTO::getOutboundId).collect(Collectors.toList()));
    }

    private List<ProjectQualityTraceEventDTO> events(ProjectQualityTraceResultDTO trace, String eventType) {
        return trace.getEvents().stream().filter(event -> eventType.equals(event.getEventType()))
                .collect(Collectors.toList());
    }

    private void assertRawRelations() {
        assertEquals(Long.valueOf(1202L), jdbcTemplate.queryForObject(
                "SELECT verify_acceptance_id FROM project_rework_record WHERE id = 1301", Long.class));
        assertEquals(Long.valueOf(1203L), jdbcTemplate.queryForObject(
                "SELECT verify_acceptance_id FROM project_rework_record WHERE id = 1302", Long.class));
        assertEquals(0, new BigDecimal("40.0000").compareTo(jdbcTemplate.queryForObject(
                "SELECT SUM(qty) FROM project_product_inbound_item WHERE acceptance_record_id = 1201",
                BigDecimal.class)));
        assertEquals(0, new BigDecimal("30.0000").compareTo(jdbcTemplate.queryForObject(
                "SELECT SUM(qty) FROM project_product_inbound_item WHERE acceptance_record_id = 1202",
                BigDecimal.class)));
        assertEquals(0, new BigDecimal("30.0000").compareTo(jdbcTemplate.queryForObject(
                "SELECT SUM(qty) FROM project_product_inbound_item WHERE acceptance_record_id = 1203",
                BigDecimal.class)));
        assertEquals(0, new BigDecimal("100.0000").compareTo(jdbcTemplate.queryForObject(
                "SELECT SUM(total_qty) FROM project_product_outbound WHERE project_id = 1001",
                BigDecimal.class)));
    }

    private void insertProjects() {
        projectBaseMapper.insert(ProjectBaseDO.builder().id(VISIBLE_PROJECT_ID).projectCode("TRACE-P-1")
                .projectName("Visible trace project").productName("Trace Pump").specModel("TP-1")
                .customerName("Trace Customer").ownerDeptId(10L).ownerUserId(901L).build());
        projectBaseMapper.insert(ProjectBaseDO.builder().id(FORBIDDEN_PROJECT_ID).projectCode("TRACE-P-2")
                .projectName("Forbidden trace project").productName("Trace Pump").specModel("TP-2")
                .customerName("Trace Customer").ownerDeptId(99L).ownerUserId(999L).build());
        projectBaseMapper.insert(ProjectBaseDO.builder().id(DISTRACTOR_PROJECT_ID).projectCode("TRACE-P-3")
                .projectName("Visible distractor project").productName("Distractor Valve").specModel("DV-1")
                .customerName("Other Customer").ownerDeptId(10L).ownerUserId(903L).build());
    }

    private void insertProcessFacts() {
        projectProcessTaskMapper.insert(ProjectProcessTaskDO.builder().id(PROCESS_TASK_ID)
                .projectId(VISIBLE_PROJECT_ID).processCode("TRACE-WELD").processName("Trace welding")
                .sortNo(1).ownerDeptId(99L).ownerUserId(999L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .startTime(LocalDateTime.of(2026, 7, 1, 8, 0)).build());
        projectProcessTaskMapper.insert(ProjectProcessTaskDO.builder().id(NEXT_PROCESS_TASK_ID)
                .projectId(VISIBLE_PROJECT_ID).processCode("TRACE-PAINT").processName("Trace painting")
                .sortNo(2).ownerDeptId(99L).ownerUserId(999L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .startTime(LocalDateTime.of(2026, 7, 1, 9, 0)).build());
        projectProcessTaskMapper.insert(ProjectProcessTaskDO.builder().id(FORBIDDEN_PROCESS_TASK_ID)
                .projectId(FORBIDDEN_PROJECT_ID).processCode("TRACE-HIDDEN").processName("Hidden process")
                .sortNo(1).ownerDeptId(99L).ownerUserId(999L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .startTime(LocalDateTime.of(2026, 7, 1, 9, 0)).build());
        projectProcessHandoverReviewMapper.insert(ProjectProcessHandoverReviewDO.builder().id(1151L)
                .projectId(VISIBLE_PROJECT_ID).previousTaskId(PROCESS_TASK_ID).nextTaskId(1102L).reviewRound(1)
                .status(ProjectProcessHandoverStatusEnum.APPROVED.getStatus())
                .submittedBy(901L).submittedAt(LocalDateTime.of(2026, 7, 2, 9, 0))
                .reviewerUserId(902L).reviewedAt(LocalDateTime.of(2026, 7, 2, 10, 0)).build());
    }

    private void insertQualityFacts() {
        insertAcceptance(1201L, "TRACE-ACC-1", LocalDate.of(2026, 7, 3), null, null);
        projectReworkRecordMapper.insert(ProjectReworkRecordDO.builder().id(1301L).reworkNo("TRACE-RW-1")
                .projectId(VISIBLE_PROJECT_ID).acceptanceId(1201L).verifyAcceptanceId(1202L).roundNo(1)
                .status(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus())
                .startTime(LocalDateTime.of(2026, 7, 4, 10, 0)).build());
        insertAcceptance(1202L, "TRACE-ACC-2", LocalDate.of(2026, 7, 5), 1201L, 1301L);
        projectReworkRecordMapper.insert(ProjectReworkRecordDO.builder().id(1302L).reworkNo("TRACE-RW-2")
                .projectId(VISIBLE_PROJECT_ID).acceptanceId(1202L).verifyAcceptanceId(1203L).roundNo(2)
                .status(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus())
                .startTime(LocalDateTime.of(2026, 7, 6, 10, 0)).build());
        insertAcceptance(1203L, "TRACE-ACC-3", LocalDate.of(2026, 7, 7), 1202L, 1302L);
        projectAcceptanceRecordMapper.insert(ProjectAcceptanceRecordDO.builder().id(1299L)
                .acceptanceNo("TRACE-FORBIDDEN-ACC").projectId(FORBIDDEN_PROJECT_ID)
                .processTaskId(FORBIDDEN_PROCESS_TASK_ID).acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                .status(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus())
                .result(ProjectAcceptanceResultEnum.QUALIFIED.getResult()).acceptanceDate(LocalDate.of(2026, 7, 3))
                .batchQty(BigDecimal.ONE.setScale(4)).qualifiedQty(BigDecimal.ONE.setScale(4))
                .unqualifiedQty(BigDecimal.ZERO.setScale(4)).build());
    }

    private void insertAcceptance(Long id, String no, LocalDate date, Long sourceId, Long reworkId) {
        projectAcceptanceRecordMapper.insert(ProjectAcceptanceRecordDO.builder().id(id).acceptanceNo(no)
                .projectId(VISIBLE_PROJECT_ID).processTaskId(PROCESS_TASK_ID)
                .acceptanceType(sourceId == null ? ProjectAcceptanceTypeEnum.INITIAL.getType()
                        : ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .sourceAcceptanceId(sourceId).reworkId(reworkId)
                .status(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus())
                .result(ProjectAcceptanceResultEnum.QUALIFIED.getResult()).acceptanceDate(date)
                .batchQty(new BigDecimal("100.0000")).qualifiedQty(new BigDecimal("100.0000"))
                .unqualifiedQty(BigDecimal.ZERO.setScale(4)).build());
    }

    private void insertFulfillmentFacts() {
        insertInbound(1401L, "TRACE-IN-1", 1201L, "40.0000", LocalDateTime.of(2026, 7, 8, 9, 0));
        insertInbound(1402L, "TRACE-IN-2", 1202L, "30.0000", LocalDateTime.of(2026, 7, 9, 9, 0));
        insertInbound(1403L, "TRACE-IN-3", 1203L, "30.0000", LocalDateTime.of(2026, 7, 10, 9, 0));
        insertOutbound(1501L, "TRACE-OUT-1", "40.0000", LocalDateTime.of(2026, 7, 11, 9, 0));
        insertOutbound(1502L, "TRACE-OUT-2", "60.0000", LocalDateTime.of(2026, 7, 12, 9, 0));
        insertSignoff(1601L, "TRACE-SIGN-1", 1501L, LocalDate.of(2026, 7, 13));
        insertSignoff(1602L, "TRACE-SIGN-2", 1502L, LocalDate.of(2026, 7, 14));
    }

    private void insertInbound(Long id, String no, Long acceptanceId, String qty, LocalDateTime confirmTime) {
        BigDecimal quantity = new BigDecimal(qty);
        projectProductInboundMapper.insert(ProjectProductInboundDO.builder().id(id).inboundNo(no)
                .projectId(VISIBLE_PROJECT_ID).inboundDate(confirmTime.toLocalDate()).totalQty(quantity)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus()).confirmTime(confirmTime).reversed(false).build());
        projectProductInboundItemMapper.insert(ProjectProductInboundItemDO.builder().id(id + 1000)
                .inboundId(id).acceptanceRecordId(acceptanceId).materialId(1701L).productName("Trace Pump")
                .unit("set").qty(quantity).build());
    }

    private void insertOutbound(Long id, String no, String qty, LocalDateTime confirmTime) {
        BigDecimal quantity = new BigDecimal(qty);
        projectProductOutboundMapper.insert(ProjectProductOutboundDO.builder().id(id).outboundNo(no)
                .projectId(VISIBLE_PROJECT_ID).customerName("Trace Customer").outboundDate(confirmTime.toLocalDate())
                .totalQty(quantity).status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .confirmTime(confirmTime).reversed(false).build());
        projectProductOutboundItemMapper.insert(ProjectProductOutboundItemDO.builder().id(id + 1000)
                .outboundId(id).materialId(1701L).productName("Trace Pump").unit("set").qty(quantity).build());
    }

    private void insertSignoff(Long id, String no, Long outboundId, LocalDate date) {
        projectDeliverySignoffMapper.insert(ProjectDeliverySignoffDO.builder().id(id).signoffNo(no)
                .projectId(VISIBLE_PROJECT_ID).outboundId(outboundId).customerName("Trace Customer")
                .signoffUser("customer").signoffDate(date)
                .status(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus()).build());
    }

}
