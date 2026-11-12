package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ProjectDashboardCostClassificationTest {
    @Test
    void classifiesHistoricalReworkAsLaborWithoutChangingSourceOrAmount() {
        ProjectCostLedgerDO historical = ProjectCostLedgerDO.builder().sourceType("rework_record")
                .costType("rework").amount(new BigDecimal("123.00")).build();
        ProjectCostLedgerDO current = ProjectCostLedgerDO.builder().sourceType("rework_labor")
                .costType("labor").amount(new BigDecimal("77.00")).build();
        ProjectDashboardCostStructureRespVO result = new ProjectDashboardFinanceAssembler()
                .buildCostStructure(Arrays.asList(historical, current));
        assertEquals(0, result.getTotalCostAmount().compareTo(new BigDecimal("200.00")));
        assertEquals(1, result.getCostTypeStructureList().size());
        assertEquals("labor", result.getCostTypeStructureList().get(0).getStructureType());
        assertEquals(0, result.getCostTypeStructureList().get(0).getAmount().compareTo(new BigDecimal("200.00")));
        assertEquals(2, result.getSourceTypeStructureList().size());
        assertEquals("rework", historical.getCostType());
    }
}
