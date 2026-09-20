package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectStockLedgerServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectStockLedgerServiceImpl projectStockLedgerService;

    @Mock
    private ProjectStockLedgerMapper projectStockLedgerMapper;

    @Test
    void testGetStockLedgerPage_delegatesMapper() {
        ProjectStockLedgerPageReqVO pageReqVO = new ProjectStockLedgerPageReqVO();
        pageReqVO.setLedgerId(100L);
        PageResult<ProjectStockLedgerDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectStockLedgerDO.builder().id(100L).build()), 1L);
        when(projectStockLedgerMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectStockLedgerDO> result = projectStockLedgerService.getStockLedgerPage(pageReqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectStockLedgerMapper).selectPage(eq(pageReqVO));
    }

}
