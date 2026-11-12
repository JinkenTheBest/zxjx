package cn.iocoder.yudao.module.project.controller.admin.ledger;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerResponseAssembler;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectCostLedgerPermissionTest {
    @Test void requiresExistingLedgerQueryPermissionBeforeCallingService() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("tester", "n/a", "ROLE_USER"));
            ProjectCostLedgerController controller=context.getBean(ProjectCostLedgerController.class);
            ProjectCostLedgerService service=context.getBean(ProjectCostLedgerService.class);
            FakePermission permission=context.getBean(FakePermission.class);
            when(service.getCostLedgerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(),0L));
            assertThrows(AccessDeniedException.class, () -> controller.getCostLedgerPage(new ProjectCostLedgerPageReqVO()));
            verifyNoInteractions(service);
            permission.allowed=true;
            assertEquals(0,controller.getCostLedgerPage(new ProjectCostLedgerPageReqVO()).getCode());
            verify(service).getCostLedgerPage(any());
        } finally { SecurityContextHolder.clearContext(); }
    }
    @Configuration @EnableGlobalMethodSecurity(prePostEnabled=true)
    static class Config {
        @Bean ProjectCostLedgerController controller() { return new ProjectCostLedgerController(); }
        @Bean ProjectCostLedgerService service() { return mock(ProjectCostLedgerService.class); }
        @Bean ProjectCostLedgerResponseAssembler assembler() { return mock(ProjectCostLedgerResponseAssembler.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projectBaseMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class); }
        @Bean cn.iocoder.yudao.module.project.service.cost.ProjectCostSourceNameQuery sourceNameQuery() { return mock(cn.iocoder.yudao.module.project.service.cost.ProjectCostSourceNameQuery.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper costApplyMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper requisitionMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper reworkMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper workReportMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper reconciliationMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper purchaseInboundMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper monthlyGroupMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper processTaskMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.freight.ProjectFreightMapper freightMapper() { return mock(cn.iocoder.yudao.module.project.dal.mysql.freight.ProjectFreightMapper.class); }
        @Bean(name="ss") FakePermission permission() { return new FakePermission(); }
    }
    public static class FakePermission {
        boolean allowed;
        public boolean hasPermission(String value) { return allowed && "project:cost-ledger:query".equals(value); }
    }
}
