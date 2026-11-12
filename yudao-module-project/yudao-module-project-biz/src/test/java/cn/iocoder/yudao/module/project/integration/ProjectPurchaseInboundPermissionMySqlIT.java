package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchaseInboundPermissionMySqlIT extends ProjectPurchaseInboundAccessMySqlSupport {
    @Test void queryGrantReadsCompanyButCannotWriteThroughRealSecurityProxy() {
        grant("query"); seedPurchase(501,null,100,102,1);
        assertEquals("COMPANY",controller.get(501L).getData().getOwnerType()); assertEquals(1L,controller.page(new ProjectPurchaseInboundPageReqVO()).getData().getTotal());
        assertEquals(1L,union.page(new ProjectInboundPageReqVO()).getData().getTotal());
        assertEquals(1L,choices(1,10,null).getTotal()); assertEquals(2,controller.planItems(100L,null,"COMPANY").getData().size());
        ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); req.setId(501L);
        assertThrows(AccessDeniedException.class,()->controller.create(req)); assertThrows(AccessDeniedException.class,()->controller.update(req));
        assertThrows(AccessDeniedException.class,()->controller.confirm(501L)); assertThrows(AccessDeniedException.class,()->controller.delete(501L));
        assertThrows(AccessDeniedException.class,()->controller.reverse(501L,"不能绕过冲销审批"));
        assertEquals("draft",jdbc.queryForObject("SELECT status FROM project_purchase_inbound WHERE id=501",String.class)); assertEquals(0,count("project_stock_ledger"));
    }

    @ParameterizedTest @ValueSource(strings={"create","update"})
    void sourceChoiceRequiresAnyOriginalInboundActionGrantAndDoesNotGrantQuery(String permission) {
        grant(permission); seedPurchase(501,null,100,102,1);
        assertEquals(1L,choices(1,10,null).getTotal()); assertEquals(1,groups(100,"COMPANY").size());
        assertEquals(2,controller.planItems(100L,null,"COMPANY").getData().size());
        assertThrows(AccessDeniedException.class,()->controller.get(501L)); assertThrows(AccessDeniedException.class,()->controller.page(new ProjectPurchaseInboundPageReqVO()));
        assertThrows(AccessDeniedException.class,()->union.page(new ProjectInboundPageReqVO()));
        ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); req.setId(501L);
        if("create".equals(permission)) {
            assertNotNull(controller.create(req).getData()); assertThrows(AccessDeniedException.class,()->controller.update(req)); assertThrows(AccessDeniedException.class,()->controller.confirm(501L));
        } else {
            assertThrows(AccessDeniedException.class,()->controller.create(req)); controller.update(req); controller.confirm(501L);
            assertEquals("confirmed",jdbc.queryForObject("SELECT status FROM project_purchase_inbound WHERE id=501",String.class));
        }
    }

    @Test void noMenuGrantDeniesAllCompanyReadAndWriteEntrypoints() {
        grant(); seedPurchase(501,null,100,102,1); ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); req.setId(501L);
        assertThrows(AccessDeniedException.class,()->choices(1,10,null)); assertThrows(AccessDeniedException.class,()->groups(100,"COMPANY"));
        assertThrows(AccessDeniedException.class,()->controller.planItems(100L,null,"COMPANY")); assertThrows(AccessDeniedException.class,()->controller.get(501L));
        assertThrows(AccessDeniedException.class,()->controller.page(new ProjectPurchaseInboundPageReqVO())); assertThrows(AccessDeniedException.class,()->union.page(new ProjectInboundPageReqVO()));
        assertThrows(AccessDeniedException.class,()->controller.create(req)); assertThrows(AccessDeniedException.class,()->controller.update(req)); assertThrows(AccessDeniedException.class,()->controller.confirm(501L));
        assertEquals(0,count("project_stock_ledger"));
    }

    @ParameterizedTest @ValueSource(ints={-1,0,201})
    void companyChoicePaginationCannotDisableBound(int size) {
        assertThrows(ServiceException.class,()->choices(1,size,null));
    }
    @Test void companyChoiceRejectsInvalidPageAndAcceptsMaximumBound() {
        assertThrows(ServiceException.class,()->choices(0,10,null)); assertEquals(1L,choices(1,200,null).getTotal());
    }

    @Test void tenantBoundaryCoversCompanyGetUpdateConfirmAndSourceReads() {
        seedPurchase(501,null,100,102,1); login(2);
        assertThrows(ServiceException.class,()->controller.get(501L)); assertThrows(ServiceException.class,()->controller.confirm(501L));
        ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); req.setId(501L);
        assertThrows(ServiceException.class,()->controller.update(req)); assertThrows(ServiceException.class,()->controller.create(req));
        assertThrows(ServiceException.class,()->controller.planItems(100L,null,"COMPANY")); assertThrows(ServiceException.class,()->groups(100,"COMPANY"));
        assertEquals(0L,controller.page(new ProjectPurchaseInboundPageReqVO()).getData().getTotal());
        assertEquals(0L,union.page(new ProjectInboundPageReqVO()).getData().getTotal());
        assertEquals(900L,choices(1,10,null).getList().get(0).getId());
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void companyRuleDoesNotOpenNullLedgersAndKeepsHandoverReviewerException(String mode) {
        scope(mode);
        jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,direction,change_qty,before_qty,after_qty,tenant_id) VALUES(20,NULL,'test',1,'in',1,0,1,1)");
        jdbc.update("INSERT INTO project_process_handover_review(id,project_id,previous_task_id,next_task_id,review_round,submitted_by,submitted_at,reviewer_user_id,status,tenant_id) VALUES(1,201,1,2,1,8,'2026-10-27',7,'pending',1),(2,201,1,2,2,8,'2026-10-27',8,'pending',1),(3,201,1,2,3,8,'2026-10-27',7,'approved',1),(4,300,1,2,1,8,'2026-10-27',7,'pending',2)");
        assertTrue(facts.ledgerIds().isEmpty()); assertEquals(Collections.singletonList(1L),facts.handoverIds());
    }
}
