package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchasePlanProjectRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectPurchaseInboundProjectReceiptStatusTest extends BaseMockitoUnitTest {

    @InjectMocks private ProjectPurchaseInboundService service;
    @InjectMocks private ProjectPurchaseInboundSourceService sourceService;
    @Mock private ProjectPlanApprovalMapper planMapper;
    @Mock private ProjectPlanPurchaseItemMapper planItemMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectPurchaseInboundMapper inboundMapper;
    @Mock private ProjectPurchaseInboundItemMapper itemMapper;

    @BeforeEach
    void attachSourceService() {
        ReflectionTestUtils.setField(service, "sourceService", sourceService);
    }

    @Test
    void calculatesPerLineCompletionOnlyForVisibleProjectsInOneBatch() {
        plan(Arrays.asList(source(1L, 10L), source(2L, 10L), source(3L, 20L),
                source(4L, 30L), source(5L, null)), Arrays.asList(project(10L), project(20L)));
        mockConfirmedHeaders(Arrays.asList(inbound(101L, 10L), inbound(102L, 20L)));
        when(itemMapper.selectByInboundIds(Arrays.asList(101L, 102L))).thenReturn(Arrays.asList(
                received(101L, 1L, "2"), received(101L, 1L, "3"), received(101L, 2L, "5"),
                received(102L, 3L, "4")));

        List<ProjectPurchasePlanProjectRespVO> options = service.planProjects(100L, "PROJECT", true);

        assertEquals(3, options.size());
        assertEquals(10L, options.get(0).getId());
        assertEquals(Boolean.TRUE, options.get(0).getFullyReceived());
        assertEquals(20L, options.get(1).getId());
        assertEquals(Boolean.FALSE, options.get(1).getFullyReceived());
        assertEquals("COMPANY", options.get(2).getOwnerType());
        assertNull(options.get(2).getFullyReceived());
        verify(planMapper).selectByIdForUpdate(100L);
        verify(inboundMapper).selectConfirmedByPlanProjects(100L, new LinkedHashSet<>(Arrays.asList(10L, 20L)));
        verify(itemMapper).selectByInboundIds(Arrays.asList(101L, 102L));
    }

    @Test
    void inconsistentQuantitiesAndCrossProjectLinesNeverCompleteAProject() {
        plan(Arrays.asList(source(1L, 10L), source(2L, 20L), source(3L, 30L), source(4L, 40L)),
                Arrays.asList(project(10L), project(20L), project(30L), project(40L)));
        mockConfirmedHeaders(Arrays.asList(inbound(101L, 10L), inbound(102L, 20L), inbound(103L, 30L)));
        when(itemMapper.selectByInboundIds(Arrays.asList(101L, 102L, 103L))).thenReturn(Arrays.asList(
                received(101L, 1L, "5"), received(101L, 2L, "5"), received(102L, 2L, "5"),
                received(103L, 3L, "6")));

        List<ProjectPurchasePlanProjectRespVO> options = service.planProjects(100L, "PROJECT", true);

        assertNull(options.get(0).getFullyReceived());
        assertNull(options.get(1).getFullyReceived());
        assertNull(options.get(2).getFullyReceived());
        assertEquals(Boolean.FALSE, options.get(3).getFullyReceived());
    }

    @Test
    void defaultProjectOptionsDoNotReadReceiptFacts() {
        plan(Collections.singletonList(source(1L, 10L)), Collections.singletonList(project(10L)));
        assertNull(service.planProjects(100L, "PROJECT").get(0).getFullyReceived());
        verifyNoInteractions(inboundMapper, itemMapper);
    }

    private void mockConfirmedHeaders(List<ProjectPurchaseInboundDO> headers) {
        when(inboundMapper.selectConfirmedByPlanProjects(eq(100L), anyCollection())).thenReturn(headers);
    }

    private void plan(List<ProjectPlanPurchaseItemDO> sources, List<ProjectBaseDO> projects) {
        when(planMapper.selectByIdForUpdate(100L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(100L).planType("purchase").status("approved").build());
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(sources);
        when(projectMapper.selectBatchIds(anyCollection())).thenReturn(projects);
    }

    private ProjectPlanPurchaseItemDO source(Long id, Long projectId) {
        return ProjectPlanPurchaseItemDO.builder().id(id).projectId(projectId)
                .ownerType(projectId == null ? "COMPANY" : "PROJECT")
                .qty(new BigDecimal("5")).unitPrice(BigDecimal.ONE).build();
    }

    private ProjectBaseDO project(Long id) {
        return ProjectBaseDO.builder().id(id).projectName("项目" + id).build();
    }

    private ProjectPurchaseInboundDO inbound(Long id, Long projectId) {
        return ProjectPurchaseInboundDO.builder().id(id).projectId(projectId).build();
    }

    private ProjectPurchaseInboundItemDO received(Long inboundId, Long planItemId, String quantity) {
        return ProjectPurchaseInboundItemDO.builder().inboundId(inboundId).planItemId(planItemId)
                .qty(new BigDecimal(quantity)).build();
    }
}
