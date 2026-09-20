package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

public interface ProjectMaterialRequisitionService {

    Long createMaterialRequisition(Long loginUserId, Long loginDeptId,
            @Valid ProjectMaterialRequisitionSaveReqVO createReqVO);

    Long createMyMaterialRequisition(Long loginUserId, Long loginDeptId,
            @Valid ProjectMaterialRequisitionSaveReqVO createReqVO);

    void updateMaterialRequisition(Long loginUserId, @Valid ProjectMaterialRequisitionSaveReqVO updateReqVO);

    void updateMyMaterialRequisition(Long loginUserId, @Valid ProjectMaterialRequisitionSaveReqVO updateReqVO);

    void deleteMaterialRequisition(Long operatorUserId, Long id);

    void withdrawMyMaterialRequisition(Long loginUserId, Long id, String reason);

    void withdrawMaterialRequisition(Long loginUserId, Long id, String reason);

    void submitMaterialRequisition(Long userId, Long id, Map<String, List<Long>> startUserSelectAssignees);

    void submitMyMaterialRequisition(Long loginUserId, Long id, Map<String, List<Long>> startUserSelectAssignees);

    void approveMaterialRequisition(Long id);

    void approveMaterialRequisition(Long id, Long operatorUserId);

    Long changeMaterialRequisition(Long userId, @Valid ProjectMaterialRequisitionChangeReqVO changeReqVO);

    ProjectMaterialRequisitionDO getMaterialRequisition(Long id);

    ProjectMaterialRequisitionDO getMyMaterialRequisition(Long loginUserId, Long id);

    ProjectMaterialRequisitionDO validateMaterialRequisition(Long id);

    List<ProjectMaterialRequisitionItemDO> getMaterialRequisitionItemList(Long requisitionId);

    List<ProjectMaterialRequisitionDO> getMaterialRequisitionVersionChain(Long id);

    List<ProjectMaterialRequisitionDO> getMyMaterialRequisitionVersionChain(Long loginUserId, Long id);

    PageResult<ProjectMaterialRequisitionDO> getMaterialRequisitionPage(ProjectMaterialRequisitionPageReqVO pageReqVO);

    PageResult<ProjectMaterialRequisitionDO> getMyMaterialRequisitionPage(Long loginUserId,
            ProjectMaterialRequisitionPageReqVO pageReqVO);

}
