package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

/** 领料归属与新请求关联契约；项目沿用原申请关联范围及行锁。 */
@Service
@Slf4j
public class ProjectMaterialRequisitionOwnershipPolicy {

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    public void validate(ProjectMaterialRequisitionSaveReqVO request) {
        if (request.getPlanApprovalId() != null) {
            throw failure("领料申请：已取消关联计划，请移除计划字段");
        }
        String ownerType = request.getOwnerType();
        if (StrUtil.isEmpty(ownerType)) {
            throw failure("领料申请：请选择成本归属");
        }
        if (!"PROJECT".equals(ownerType) && !"COMPANY".equals(ownerType)) {
            throw failure("领料申请：成本归属仅支持PROJECT或COMPANY");
        }
        Long projectId = request.getProjectId();
        if ("COMPANY".equals(ownerType)) {
            if (projectId != null) throw failure("领料申请：公司归属不能关联项目");
            return;
        }
        if (projectId == null || projectId <= 0) {
            throw failure("领料申请：项目归属必须选择有效项目");
        }
        if (projectBaseMapper.selectByIdForApplicationForUpdate(projectId) == null) {
            log.warn("领料申请归属校验失败：项目不存在或不属于当前租户，项目编号={}", projectId);
            throw exception(PROJECT_NOT_EXISTS);
        }
    }

    private ServiceException failure(String message) {
        log.warn(message);
        return new ServiceException(BAD_REQUEST.getCode(), message);
    }
}
