package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseGroupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.ProjectFreightDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.freight.ProjectFreightMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class ProjectCostSourceNewNamesTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectCostSourceNameQuery query;
    @Mock private ProjectMonthlyExpenseGroupMapper groups;
    @Mock private ProjectProcessTaskMapper tasks;
    @Mock private ProjectFreightMapper freight;
    @Mock private ProjectReworkRecordMapper rework;

    @Test void resolvesVisibleMonthlyAndProcessDocumentsByDocumentId() {
        ProjectMonthlyExpenseGroupDO group = new ProjectMonthlyExpenseGroupDO();
        group.setId(10L); group.setExpenseMonth("2026-10"); group.setExpenseType("manufacturing");
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(20L).processName("装配").build();
        when(groups.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(group));
        when(tasks.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(task));
        ProjectCostLedgerRespVO monthly = row("monthly_manufacturing_allocation", 100L, 10L);
        ProjectCostLedgerRespVO labor = row("process_initial_labor", 200L, 20L);
        ProjectCostLedgerRespVO inaccessible = row("process_dispatch_labor", 201L, 21L);
        query.fill(Arrays.asList(monthly, labor, inaccessible));
        assertEquals("2026-10 制造费用", monthly.getSourceDescription());
        assertEquals("装配", labor.getSourceDescription());
        assertNull(inaccessible.getSourceDescription());
        verify(groups).selectBatchIds(Collections.singletonList(10L));
        verify(tasks).selectBatchIds(Arrays.asList(20L, 21L));
    }
    @Test void resolvesFreightAndReworkSourceNamesWithoutDisplayingInternalIds() {
        ProjectFreightDO doc = ProjectFreightDO.builder().id(30L).occurDate(LocalDate.of(2026, 10, 1)).build();
        ProjectReworkRecordDO record = new ProjectReworkRecordDO();
        record.setId(40L); record.setReworkNo("FG-001");
        when(freight.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(doc));
        when(rework.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(record));
        ProjectCostLedgerRespVO freightRow = row("freight_allocation", 300L, 30L);
        ProjectCostLedgerRespVO laborRow = row("rework_labor", 400L, 40L);
        query.fill(Arrays.asList(freightRow, laborRow));
        assertEquals("2026-10-01 运费", freightRow.getSourceDescription());
        assertEquals("FG-001", laborRow.getSourceNo());
    }

    private ProjectCostLedgerRespVO row(String source, Long id, Long documentId) {
        ProjectCostLedgerRespVO row = new ProjectCostLedgerRespVO();
        row.setSourceType(source); row.setSourceId(id); row.setSourceDocumentId(documentId); return row;
    }
}
