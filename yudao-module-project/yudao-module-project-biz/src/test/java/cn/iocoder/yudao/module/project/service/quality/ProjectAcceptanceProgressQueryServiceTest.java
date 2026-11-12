package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectAcceptanceProgressQueryServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectAcceptanceProgressQueryService service;
    @Mock private ProjectAcceptanceRecordMapper recordMapper;
    @Mock private ProjectProductInboundItemMapper inboundItemMapper;
    @Mock private ProjectReworkRecordMapper reworkMapper;

    private ProjectAcceptanceApplicationRespVO row() {
        ProjectAcceptanceApplicationRespVO row = new ProjectAcceptanceApplicationRespVO();
        row.setProjectId(10L); row.setAcceptanceRecordId(1L); row.setStatus("rework_pending");
        row.setResult("mixed"); row.setReworkId(9L); return row;
    }
    private void records(String qualified, String unqualified, String inbound) {
        when(recordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
            ProjectAcceptanceRecordDO.builder().id(1L).projectId(10L).status("mixed")
                .qualifiedQty(new BigDecimal(qualified)).unqualifiedQty(new BigDecimal(unqualified)).build()));
        when(inboundItemMapper.selectConfirmedQtyByAcceptanceRecordIds(anyCollection())).thenReturn(
            inbound == null ? Collections.emptyList() : Collections.singletonList(ProjectProductInboundItemDO.builder()
                .acceptanceRecordId(1L).qty(new BigDecimal(inbound)).build()));
    }
    @Test void originalMixedResultAndStatusRemainWhileProgressIsComplete() {
        records("1", "2", "1");
        when(reworkMapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(Collections.singletonList(
            ProjectReworkRecordDO.builder().id(9L).projectId(10L).acceptanceId(1L).status("recheck_qualified").build()));
        ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("completed", row.getCurrentProgress().getInboundStatus());
        assertEquals("recheck_qualified", row.getCurrentProgress().getReworkStatus());
        assertEquals(new BigDecimal("1"), row.getCurrentProgress().getInboundQty());
        assertEquals("rework_pending", row.getStatus()); assertEquals("mixed", row.getResult());
    }
    @Test void qualifiedReinspectionDoesNotReuseItsSourceRework() {
        records("2", "0", "2");
        ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("completed", row.getCurrentProgress().getInboundStatus());
        assertEquals("not_required", row.getCurrentProgress().getReworkStatus());
    }
    @Test void partiallyInboundReportsExactQuantities() {
        records("5", "0", "2.5"); ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("partial", row.getCurrentProgress().getInboundStatus());
        assertEquals(new BigDecimal("5"), row.getCurrentProgress().getQualifiedQty());
        assertEquals(new BigDecimal("2.5"), row.getCurrentProgress().getInboundQty());
    }
    @Test void noConfirmedInboundIsPendingAndDraftDoesNotCount() {
        records("2", "0", null); ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("pending", row.getCurrentProgress().getInboundStatus());
        assertEquals(BigDecimal.ZERO, row.getCurrentProgress().getInboundQty());
    }
    @Test void noResultDoesNotPretendToBeCompleted() {
        ProjectAcceptanceApplicationRespVO row = row(); row.setAcceptanceRecordId(null); row.setStatus("submitted");
        service.fill(Collections.singletonList(row)); assertEquals("pending_inspection", row.getCurrentProgress().getInboundStatus());
        verifyNoInteractions(recordMapper, inboundItemMapper, reworkMapper);
    }
    @Test void missingVisibleRecordIsExplicitlyUnavailable() {
        ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("unavailable", row.getCurrentProgress().getInboundStatus());
        assertNull(row.getCurrentProgress().getInboundQty());
    }
    @Test void missingReworkDoesNotBecomeNotRequired() {
        records("0", "2", null); ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("not_required", row.getCurrentProgress().getInboundStatus());
        assertEquals("unavailable", row.getCurrentProgress().getReworkStatus());
    }
    @Test void impossibleInboundFailsAtChineseBusinessNode() {
        records("1", "0", "2");
        ServiceException failure = assertThrows(ServiceException.class, () -> service.fill(Collections.singletonList(row())));
        assertTrue(failure.getMessage().startsWith("验收当前进度读取"));
    }
    @Test void crossProjectResultMustNotBeExposed() {
        when(recordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
            ProjectAcceptanceRecordDO.builder().id(1L).projectId(99L).qualifiedQty(BigDecimal.ONE).unqualifiedQty(BigDecimal.ZERO).build()));
        ProjectAcceptanceApplicationRespVO row = row(); service.fill(Collections.singletonList(row));
        assertEquals("unavailable", row.getCurrentProgress().getInboundStatus());
    }
}
