package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for the project archive.
 */
@Component
public class ProjectPrintProjectAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_base";
    private static final String FIELD_PROJECT_NO = "projectNo";
    private static final Set<String> FIXED_FIELD_CODES = Collections.singleton(FIELD_PROJECT_NO);

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Set<String> getFixedFieldCodes() {
        return FIXED_FIELD_CODES;
    }

    @Override
    public ProjectPrintFieldData loadFieldData(Long bizId) {
        ProjectBaseDO project = projectBaseMapper.selectById(bizId);
        if (project == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_PROJECT_NO, project.getProjectCode());
        return new ProjectPrintFieldData(fixedFields, project.getCustomData());
    }

}
