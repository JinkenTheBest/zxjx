package cn.iocoder.yudao.module.project.service.operationlog;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;

import java.util.Map;

/** 只解析现有日志查询支持的对象及其已持久化快照键，不查询其它业务表或输出完整快照。 */
final class ProjectOperationLogBusinessSnapshotReader {

    private ProjectOperationLogBusinessSnapshotReader() {
    }

    static void fill(ProjectOperationLogRespVO response, ProjectOperationLogDO log) {
        if (log == null || log.getObjectCode() == null) return;
        String noKey = null;
        String descriptionKey = null;
        switch (log.getObjectCode()) {
            case "project":
                noKey = "projectCode";
                descriptionKey = "projectName";
                break;
            case "project_contract":
                noKey = "contractNo";
                descriptionKey = "remark";
                break;
            case "project_cost_apply":
                // 变更日志的 bizId 是原申请，不能把后继版本的单号当成本条来源。
                boolean costChange = "cost_apply_change".equals(log.getActionType());
                noKey = costChange ? "sourceApplyNo" : "applyNo";
                descriptionKey = costChange ? "sourceDescription" : "description";
                break;
            case "project_material_requisition":
                boolean requisitionChange = "material_requisition_change".equals(log.getActionType());
                noKey = requisitionChange ? "sourceRequisitionNo" : "requisitionNo";
                descriptionKey = requisitionChange ? "sourceReason" : "reason";
                break;
            case "project_plan_approval":
                noKey = "planNo";
                descriptionKey = "content";
                break;
            case "project_product_outbound":
                noKey = "outboundNo";
                descriptionKey = "remark";
                break;
            case "project_delivery_signoff":
                noKey = "signoffNo";
                descriptionKey = "signoffRemark";
                break;
            case "project_warranty":
                descriptionKey = "problem";
                break;
            case "project_work_report":
                // 报工现有快照只含编号、日期和进度，没有单号或文字描述。
                break;
            default:
                return;
        }
        if ("attachment_delete".equals(log.getActionType())) {
            // 附件删除日志沿用所属业务对象编码，但快照内容是附件自身。
            noKey = null;
            descriptionKey = "fileName";
        }
        response.setBizNo(text(log, noKey));
        response.setBizDescription(text(log, descriptionKey));
        if ("project_plan_approval".equals(log.getObjectCode())
                && !"attachment_delete".equals(log.getActionType()) && response.getBizDescription() == null) {
            response.setBizDescription(text(log, "reason"));
        }
    }

    private static String text(ProjectOperationLogDO log, String key) {
        if (key == null) return null;
        String after = text(log.getAfterSnapshot(), key);
        return after != null ? after : text(log.getBeforeSnapshot(), key);
    }

    private static String text(Map<String, Object> snapshot, String key) {
        Object value = snapshot == null ? null : snapshot.get(key);
        // 不把数字 ID、数组、自定义字段或嵌套对象字符串化为业务名称。
        return value instanceof String && StrUtil.isNotBlank((String) value) ? (String) value : null;
    }
}
