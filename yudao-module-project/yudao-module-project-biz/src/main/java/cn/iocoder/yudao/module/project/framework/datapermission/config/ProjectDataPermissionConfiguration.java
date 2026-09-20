package cn.iocoder.yudao.module.project.framework.datapermission.config;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRuleCustomizer;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectAiDataPermissionRule;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Project module resource data-permission mapping.
 */
@Configuration(proxyBeanMethods = false)
public class ProjectDataPermissionConfiguration {

    @Bean
    public DeptDataPermissionRuleCustomizer projectDeptDataPermissionRuleCustomizer() {
        return rule -> {
            rule.addDeptColumn("project_base", "owner_dept_id");
            rule.addUserColumn("project_base", "owner_user_id");

            rule.addDeptColumn("project_process_task", "owner_dept_id");
            rule.addUserColumn("project_process_task", "owner_user_id");

            rule.addDeptColumn("project_work_report", "report_dept_id");
            rule.addUserColumn("project_work_report", "report_user_id");

            rule.addDeptColumn("project_cost_apply", "applicant_dept_id");
            rule.addUserColumn("project_cost_apply", "applicant_user_id");

            rule.addDeptColumn("project_material_requisition", "applicant_dept_id");
            rule.addUserColumn("project_material_requisition", "applicant_user_id");

            rule.addDeptColumn("project_plan_approval", "applicant_dept_id");
            rule.addUserColumn("project_plan_approval", "applicant_user_id");
        };
    }

    @Bean
    public DataPermissionRule projectResourceDataPermissionRule(PermissionCommonApi permissionApi) {
        return new ProjectResourceDataPermissionRule(permissionApi);
    }

    @Bean
    public DataPermissionRule projectAiDataPermissionRule(PermissionCommonApi permissionApi) {
        return new ProjectAiDataPermissionRule(permissionApi);
    }

}
