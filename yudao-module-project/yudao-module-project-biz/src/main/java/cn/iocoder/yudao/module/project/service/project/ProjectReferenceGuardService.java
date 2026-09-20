package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectReferenceMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

/**
 * Checks whether a project still has business facts that prohibit deletion.
 */
@Service
public class ProjectReferenceGuardService {

    @Resource
    private ProjectReferenceMapper projectReferenceMapper;

    public boolean hasBlockingReference(Long projectId) {
        return projectReferenceMapper.existsByProjectId(projectId);
    }

}
