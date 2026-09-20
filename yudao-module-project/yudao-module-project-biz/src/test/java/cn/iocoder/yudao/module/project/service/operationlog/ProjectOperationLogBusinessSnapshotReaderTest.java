package cn.iocoder.yudao.module.project.service.operationlog;

import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ProjectOperationLogBusinessSnapshotReaderTest {

    @ParameterizedTest
    @CsvSource({
            "project, projectCode, projectName",
            "project_contract, contractNo, remark",
            "project_cost_apply, applyNo, description",
            "project_material_requisition, requisitionNo, reason",
            "project_plan_approval, planNo, content",
            "project_product_outbound, outboundNo, remark",
            "project_delivery_signoff, signoffNo, signoffRemark"
    })
    void readsOnlyKnownFieldsAndPrefersAfterSnapshot(String objectCode, String noKey, String descriptionKey) {
        Map<String, Object> before = snapshot(noKey, "旧单号", descriptionKey, "原描述");
        Map<String, Object> after = snapshot(noKey, "001234", descriptionKey, "真实业务描述");
        ProjectOperationLogRespVO response = read(objectCode, null, before, after);

        assertEquals("001234", response.getBizNo());
        assertEquals("真实业务描述", response.getBizDescription());
        assertEquals("001234", after.get(noKey));
        assertEquals("旧单号", before.get(noKey));
    }

    @Test
    void deletedRecordFallsBackToBeforeSnapshotWithoutExposingOtherSnapshotFields() {
        Map<String, Object> before = snapshot("contractNo", "HT-2026", "remark", "维修合同");
        before.put("customData", Collections.singletonMap("privateField", "不应输出"));
        ProjectOperationLogRespVO response = read("project_contract", "contract_void", before,
                Collections.singletonMap("deleted", true));

        assertEquals("HT-2026", response.getBizNo());
        assertEquals("维修合同", response.getBizDescription());
    }

    @ParameterizedTest
    @CsvSource({
            "project_cost_apply, cost_apply_change, sourceApplyNo, sourceDescription, successorApplyNo, successorDescription",
            "project_material_requisition, material_requisition_change, sourceRequisitionNo, sourceReason, successorRequisitionNo, successorReason"
    })
    void versionChangeKeepsSourceDocumentInsteadOfSuccessor(String objectCode, String actionType,
            String sourceNoKey, String sourceDescriptionKey, String successorNoKey, String successorDescriptionKey) {
        Map<String, Object> after = snapshot(sourceNoKey, "源单据", sourceDescriptionKey, "原申请内容");
        after.put(successorNoKey, "后继单据");
        after.put(successorDescriptionKey, "后继申请内容");

        ProjectOperationLogRespVO response = read(objectCode, actionType, Collections.emptyMap(), after);

        assertEquals("源单据", response.getBizNo());
        assertEquals("原申请内容", response.getBizDescription());
    }

    @Test
    void warrantyUsesProblemDescriptionWithoutInventingNumber() {
        ProjectOperationLogRespVO response = read("project_warranty", "warranty_action", null,
                snapshot("signoffId", 20L, "problem", "设备漏油"));

        assertNull(response.getBizNo());
        assertEquals("设备漏油", response.getBizDescription());
    }

    @Test
    void planUsesRealReasonWhenContentIsUnavailable() {
        ProjectOperationLogRespVO response = read("project_plan_approval", null, null,
                snapshot("planNo", "JH-2026", "reason", "设备检修"));

        assertEquals("JH-2026", response.getBizNo());
        assertEquals("设备检修", response.getBizDescription());
    }

    @Test
    void attachmentDeletionUsesFileNameNotBusinessIdOrFileUrl() {
        Map<String, Object> before = snapshot("fileName", "检修照片.jpg", "fileUrl", "https://example.test/private");
        ProjectOperationLogRespVO response = read("project_cost_apply", "attachment_delete", before,
                Collections.singletonMap("deleted", true));

        assertNull(response.getBizNo());
        assertEquals("检修照片.jpg", response.getBizDescription());
    }

    @Test
    void contractAssociationAndWorkReportWithoutReadableFieldsStayNull() {
        ProjectOperationLogRespVO contract = read("project_contract", "contract_bind",
                Collections.singletonMap("contractId", 11L), Collections.singletonMap("contractId", 12L));
        ProjectOperationLogRespVO report = read("project_work_report", "work_report_update", null,
                snapshot("reportId", 21L, "processTaskId", 22L));

        assertNull(contract.getBizNo());
        assertNull(contract.getBizDescription());
        assertNull(report.getBizNo());
        assertNull(report.getBizDescription());
    }

    @Test
    void unknownObjectsAndAbsentSnapshotsStayNull() {
        ProjectOperationLogRespVO unknown = read("unknown_object", "attachment_delete", null,
                snapshot("applyNo", "不能跨对象取单号", "fileName", "不能跨对象取描述"));
        ProjectOperationLogRespVO absent = read("project_cost_apply", null, null, null);

        assertNull(unknown.getBizNo());
        assertNull(unknown.getBizDescription());
        assertNull(absent.getBizNo());
        assertNull(absent.getBizDescription());
    }

    @Test
    void numericAndNestedValuesAreNotStringifiedOrGuessed() {
        Map<String, Object> after = snapshot("applyNo", 123L, "description", Collections.singletonMap("id", 8L));
        after.put("customData", snapshot("applyNo", "不能使用", "description", "自由字段"));
        ProjectOperationLogRespVO response = read("project_cost_apply", null, null, after);

        assertNull(response.getBizNo());
        assertNull(response.getBizDescription());
    }

    private ProjectOperationLogRespVO read(String objectCode, String actionType,
            Map<String, Object> before, Map<String, Object> after) {
        ProjectOperationLogDO log = ProjectOperationLogDO.builder().id(1L).bizId(123L)
                .objectCode(objectCode).actionType(actionType).beforeSnapshot(before).afterSnapshot(after).build();
        ProjectOperationLogRespVO response = new ProjectOperationLogRespVO();
        ProjectOperationLogBusinessSnapshotReader.fill(response, log);
        return response;
    }

    private Map<String, Object> snapshot(String firstKey, Object firstValue, String secondKey, Object secondValue) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(firstKey, firstValue);
        result.put(secondKey, secondValue);
        return result;
    }
}
