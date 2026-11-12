package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.service.plan.dto.ProjectPlanApprovalPageDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchaseInboundAccessMySqlIT extends ProjectPurchaseInboundAccessMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void companyGetAndPageKeepProjectAndTenantBoundary(String mode) {
        scope(mode); seedPurchase(501,null,100,102,1); seedPurchase(502,200L,100,101,1);
        seedPurchase(503,201L,100,104,1); seedPurchase(504,null,900,901,2);
        ProjectPurchaseInboundRespVO company=controller.get(501L).getData();
        assertEquals("COMPANY",company.getOwnerType()); assertEquals("公司采购",company.getProjectName());
        assertThrows(ServiceException.class,()->controller.get(503L)); assertThrows(ServiceException.class,()->controller.get(504L));
        ProjectPurchaseInboundPageReqVO req=new ProjectPurchaseInboundPageReqVO(); req.setPageSize(10);
        PageResult<ProjectPurchaseInboundRespVO> page=controller.page(req).getData();
        assertEquals("none".equals(mode)?1L:2L,page.getTotal());
        if(!"none".equals(mode))assertEquals("项目甲",controller.get(502L).getData().getProjectName());
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void companyCapacityAndCreateUpdateConfirmIgnoreOnlyParentApplicantScope(String mode) {
        scope(mode); assertNull(plans.selectById(100L));
        Map<String,List<Map<String,Object>>> before=snapshot("project_plan_purchase_item","project_cost_ledger","project_company_cost");
        assertDecimal("3",controller.planItems(100L,null,"COMPANY").getData().get(0).getRemainingQty());
        ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); Long id=controller.create(req).getData();
        req.setId(id); req.setRemark("修改公司草稿"); controller.update(req);
        assertEquals("修改公司草稿",controller.get(id).getData().getRemark()); controller.confirm(id); controller.confirm(id);
        assertEquals("confirmed",controller.get(id).getData().getStatus()); assertDecimal("0",controller.planItems(100L,null,"COMPANY").getData().get(0).getRemainingQty());
        assertEquals(1,count("project_stock_ledger")); assertDecimal("3",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));
        assertEquals(before,snapshot("project_plan_purchase_item","project_cost_ledger","project_company_cost"));
        assertNull(plans.selectById(100L)); assertTrue(facts.ledgerIds().isEmpty(),"公司入库授权不能放开其他NULL项目流水");
        assertThrows(ServiceException.class,()->controller.create(request("COMPANY",null,11,102)));
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void unionPaginationFiltersAndNamesUseAuthorizedRows(String mode) {
        scope(mode); seedPurchase(501,null,100,102,1); seedPurchase(502,200L,100,101,1);
        seedPurchase(503,201L,100,104,1); seedPurchase(504,null,900,901,2);
        seedAcceptance(601,200); seedAcceptance(602,201);
        ProjectInboundPageReqVO req=new ProjectInboundPageReqVO(); req.setPageSize(1); req.setWarehouseId("11");
        PageResult<ProjectInboundRespVO> result=union.page(req).getData(); assertEquals("none".equals(mode)?1L:3L,result.getTotal());
        List<Long> seen=new ArrayList<>();
        for(int n=1;n<=result.getTotal();n++) { req.setPageNo(n); ProjectInboundRespVO row=union.page(req).getData().getList().get(0); seen.add(row.getId());
            assertEquals(row.getProjectId()==null?"COMPANY":"PROJECT",row.getOwnerType());
            assertEquals(row.getProjectId()==null?"公司采购":"项目甲",row.getProjectName()); }
        assertEquals(new HashSet<>(seen).size(),seen.size()); assertTrue(seen.contains(501L)); assertFalse(seen.contains(503L)); assertFalse(seen.contains(504L));
        req.setPageNo(1); req.setInboundType("purchase"); assertEquals("none".equals(mode)?1L:2L,union.page(req).getData().getTotal());
        req.setInboundNo("501"); assertEquals(1L,union.page(req).getData().getTotal());
        req.setWarehouseId("12"); assertEquals(0L,union.page(req).getData().getTotal());
        req.setWarehouseId("11"); req.setStatus("confirmed"); assertEquals(0L,union.page(req).getData().getTotal());
        req.setStatus(null); req.setInboundNo(null); req.setProjectId(201L); assertEquals(0L,union.page(req).getData().getTotal());
        req.setProjectId(null); req.setDeliveryUnit("单位"); assertEquals(0L,union.page(req).getData().getTotal());
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void companyChoicesAndGroupsDoNotExposeMixedProjectsOrPublicPlan(String mode) {
        scope(mode); PageResult<ProjectPurchaseInboundCompanySourceRespVO> page=choices(1,1,"CG"); assertEquals(1L,page.getTotal()); assertEquals(100L,page.getList().get(0).getId());
        assertEquals("CG-100",page.getList().get(0).getPlanNo());
        com.fasterxml.jackson.databind.JsonNode json=new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(page.getList().get(0));
        assertEquals(2,json.size()); assertTrue(json.has("id")&&json.has("planNo"));
        List<ProjectPurchasePlanProjectRespVO> groups=groups(100,"COMPANY"); assertEquals(1,groups.size());
        assertEquals("COMPANY",groups.get(0).getOwnerType()); assertNull(groups.get(0).getId());
        assertEquals(0,choices(2,1,"CG").getList().size()); assertEquals(0L,choices(1,10,"missing").getTotal());
        assertNull(plans.selectById(100L)); ProjectPlanApprovalPageDTO publicReq=new ProjectPlanApprovalPageDTO();
        assertEquals(0L,plans.selectPage(publicReq).getTotal());
        assertThrows(ServiceException.class,()->controller.planItems(100L,200L,"PROJECT"));
        assertThrows(ServiceException.class,()->groups(100,"PROJECT"));
    }

    @ParameterizedTest @ValueSource(strings={"draft","deleted-plan","deleted-source","project-source","invalid-company","other-tenant","not-purchase"})
    void companySourceAdmissionRejectsInvalidFactsBeforeWrites(String mode) {
        switch(mode) {
            case "draft": jdbc.update("UPDATE project_plan_approval SET status='draft' WHERE id=100"); break;
            case "deleted-plan": jdbc.update("UPDATE project_plan_approval SET deleted=1 WHERE id=100"); break;
            case "deleted-source": jdbc.update("UPDATE project_plan_purchase_item SET deleted=1 WHERE owner_type='COMPANY'"); break;
            case "project-source": jdbc.update("UPDATE project_plan_purchase_item SET owner_type='PROJECT',project_id=200 WHERE owner_type='COMPANY'"); break;
            case "invalid-company": jdbc.update("UPDATE project_plan_purchase_item SET project_id=200 WHERE owner_type='COMPANY'"); break;
            case "other-tenant": jdbc.update("UPDATE project_plan_approval SET tenant_id=2 WHERE id=100"); break;
            default: jdbc.update("UPDATE project_plan_approval SET plan_type='outsourcing' WHERE id=100");
        }
        assertEquals(0L,choices(1,10,null).getTotal());
        assertThrows(ServiceException.class,()->controller.planItems(100L,null,"COMPANY"));
        assertThrows(ServiceException.class,()->controller.create(request("COMPANY",null,11,102)));
        seedPurchase(501,null,100,102,1); ProjectPurchaseInboundSaveReqVO req=request("COMPANY",null,11,102); req.setId(501L);
        assertThrows(ServiceException.class,()->controller.update(req)); assertThrows(ServiceException.class,()->controller.confirm(501L));
        assertEquals("draft",jdbc.queryForObject("SELECT status FROM project_purchase_inbound WHERE id=501",String.class)); assertEquals(0,count("project_stock_ledger"));
    }

    @Test void visibleProjectPathAndLegacyGroupsKeepTheirOriginalScope() {
        scope("self"); jdbc.update("UPDATE project_plan_approval SET applicant_user_id=7 WHERE id=100");
        List<ProjectPurchasePlanProjectRespVO> rows=service.planProjects(100L); assertEquals(2,rows.size());
        assertTrue(rows.stream().anyMatch(r->Long.valueOf(200).equals(r.getId()))); assertFalse(rows.stream().anyMatch(r->Long.valueOf(201).equals(r.getId())));
        assertThrows(ServiceException.class,()->controller.planItems(100L,201L,"PROJECT"));
        Long id=controller.create(request("PROJECT",200L,11,101)).getData(); controller.confirm(id);
        assertEquals("PROJECT",controller.get(id).getData().getOwnerType());
        assertThrows(ServiceException.class,()->groups(100,"OTHER"));
    }
}
