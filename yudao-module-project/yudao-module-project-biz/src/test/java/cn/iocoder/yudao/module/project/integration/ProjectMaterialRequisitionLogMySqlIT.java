package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

class ProjectMaterialRequisitionLogMySqlIT extends ProjectMaterialRequisitionLogMySqlSupport {
    @Test void departmentMayReadCompanyLogsRegardlessOfLogOperator() throws Exception {
        log(101,OBJECT,11,null,1);
        String before=snapshot();
        assertEquals(Collections.singletonList(101L),ids(page(null,11)));
        assertTrue(trace.sql.stream().anyMatch(s->s.contains("project_material_requisition")&&s.contains("applicant_dept_id in (8)")),trace.sql.toString());
        assertTrue(trace.sql.stream().filter(s->s.contains("project_operation_log")).allMatch(s->s.contains("tenant_id = 1")&&!s.contains("pb.owner_dept_id")),trace.sql.toString());
        assertTrue(trace.sql.stream().allMatch(s->s.startsWith("select")&&!s.contains("for update")),trace.sql.toString());
        assertEquals(before,snapshot());
    }
    @Test void selfMayReadOwnCompanySourceOutsideDepartment() {
        scope(1,7,true); log(102,OBJECT,12,null,1);
        assertEquals(Collections.singletonList(102L),ids(page(null,12)));
        assertTrue(trace.sql.stream().anyMatch(s->s.contains("applicant_user_id = 7")),trace.sql.toString());
    }
    @Test void departmentCannotReadOtherCompanySource() throws Exception {
        log(103,OBJECT,13,null,1); deniedBeforeLogs(request(null,OBJECT,13),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void selfCannotReadAnotherApplicantEvenInSameDepartment() throws Exception {
        scope(1,7,true); log(104,OBJECT,11,null,1); deniedBeforeLogs(request(null,OBJECT,11),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void emptyDepartmentAndNoSelfCannotRead() throws Exception {
        scope(1,7,false); deniedBeforeLogs(request(null,OBJECT,10),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void otherTenantSourceCannotAuthorizeLogs() throws Exception {
        log(105,OBJECT,14,null,1); deniedBeforeLogs(request(null,OBJECT,14),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void deletedSourceCannotAuthorizeLogs() throws Exception {
        log(106,OBJECT,15,null,1); deniedBeforeLogs(request(null,OBJECT,15),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void missingSourceCannotAuthorizeLogs() throws Exception {
        log(107,OBJECT,999,null,1); deniedBeforeLogs(request(null,OBJECT,999),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
    @Test void companyQueryIsExactTenantObjectBizAndNullProjectWithPagination() throws Exception {
        log(110,OBJECT,10,null,1); log(111,OBJECT,10,null,1); log(112,OBJECT,10,null,1);
        jdbc.update("UPDATE project_operation_log SET deleted=1 WHERE id=112");
        log(113,OBJECT,11,null,1); log(114,"project_cost_apply",10,null,1);
        log(115,OBJECT,10,100L,1); log(116,OBJECT,10,0L,1); log(117,OBJECT,10,null,2);
        String before=snapshot(); ProjectOperationLogPageReqVO req=request(null,"  "+OBJECT+"  ",10); req.setPageSize(1);
        PageResult<ProjectOperationLogDO> first=service.getOperationLogPage(req);
        assertEquals(2L,first.getTotal()); assertEquals(Collections.singletonList(111L),ids(first));
        req.setPageNo(2); assertEquals(Collections.singletonList(110L),ids(service.getOperationLogPage(req)));
        assertEquals(before,snapshot());
        assertTrue(trace.sql.stream().filter(s->s.contains("project_operation_log")).allMatch(s->s.contains("project_id is null")&&s.contains("object_code =")&&s.contains("biz_id =")&&s.contains("tenant_id = 1")),trace.sql.toString());
    }
    @Test void authorizedSourceWithNoLogsIsEmptyWithoutWrite() throws Exception {
        String before=snapshot(); PageResult<ProjectOperationLogDO> result=page(null,10);
        assertEquals(0L,result.getTotal()); assertTrue(result.getList().isEmpty()); assertEquals(before,snapshot());
    }
    @Test void scopedIgnoreDoesNotLeakAfterCompanyQuery() {
        log(120,OBJECT,10,null,1); log(121,OBJECT,20,100L,1);
        assertEquals(Collections.singletonList(120L),ids(page(null,10)));
        assertTrue(logs.selectListByObjectCodeAndBizId(OBJECT,10L).isEmpty());
        assertEquals(Collections.singletonList(121L),ids(page(100L,20)));
    }
    @Test void projectSourceStillRequiresProjectAndOriginalSourceVisibility() throws Exception {
        log(130,OBJECT,20,100L,1); assertEquals(Collections.singletonList(130L),ids(page(100L,20)));
        deniedBeforeLogs(request(null,OBJECT,20),400);
        deniedBeforeLogs(request(100L,OBJECT,22),PROJECT_NOT_EXISTS.getCode());
        deniedBeforeLogs(request(200L,OBJECT,21),PROJECT_NOT_EXISTS.getCode());
        deniedBeforeLogs(request(100L,OBJECT,10),PROJECT_NOT_EXISTS.getCode());
    }
    @Test void zeroProjectIsNotCompanySentinel() throws Exception {
        deniedBeforeLogs(request(0L,OBJECT,10),400);
    }
    @Test void otherObjectsWithNullProjectRemainRejected() throws Exception {
        for(String object:Arrays.asList("project_product_outbound","project_delivery_signoff","project_cost_apply","project_work_report","project_warranty")) deniedBeforeLogs(request(null,object,10),400);
        deniedBeforeLogs(request(null,"unregistered_object",10),400);
    }
    @Test void multiProjectPurchasePlanRetainsOriginalExceptionAndScope() throws Exception {
        log(140,"project_plan_approval",30,null,1); log(141,"project_plan_approval",30,null,2);
        assertEquals(Collections.singletonList(140L),ids(service.getOperationLogPage(request(null,"project_plan_approval",30))));
        deniedBeforeLogs(request(null,"project_plan_approval",31),400);
        deniedBeforeLogs(request(null,"project_plan_approval",32),PROJECT_NOT_EXISTS.getCode());
    }
    @Test void sameTenantScopeRecheckedOnEveryRequest() throws Exception {
        log(150,OBJECT,10,null,1); assertEquals(Collections.singletonList(150L),ids(page(null,10)));
        scope(1,99,false,99L); deniedBeforeLogs(request(null,OBJECT,10),MATERIAL_REQUISITION_NOT_EXISTS.getCode());
    }
}
