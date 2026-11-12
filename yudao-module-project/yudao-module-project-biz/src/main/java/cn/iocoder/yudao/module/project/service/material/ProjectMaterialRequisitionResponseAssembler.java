package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 补齐申请关联名称和实际明细条数，完整明细仍仅由详情接口返回。 */
@Component
public class ProjectMaterialRequisitionResponseAssembler {

    @Resource
    private ProjectMaterialRequisitionItemMapper itemMapper;
    @Resource
    private ProjectApplicationResponseAssembler applicationResponseAssembler;
    @Resource
    private ProjectMaterialMapper materialMapper;

    public ProjectMaterialRequisitionRespVO fill(ProjectMaterialRequisitionRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectMaterialRequisitionRespVO> fill(PageResult<ProjectMaterialRequisitionRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    public List<ProjectMaterialRequisitionRespVO> fill(List<ProjectMaterialRequisitionRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        responses.forEach(response -> response.setOwnerType(response.getProjectId() == null ? "COMPANY" : "PROJECT"));
        applicationResponseAssembler.fillMaterials(responses);
        List<Long> ids = responses.stream().map(ProjectMaterialRequisitionRespVO::getId)
                .collect(Collectors.toList());
        Map<Long, Long> counts = itemMapper.selectListByRequisitionIds(ids).stream()
                .collect(Collectors.groupingBy(ProjectMaterialRequisitionItemDO::getRequisitionId,
                        Collectors.counting()));
        responses.forEach(response -> response.setItemCount(
                Math.toIntExact(counts.getOrDefault(response.getId(), 0L))));
        fillMaterialNames(responses);
        return responses;
    }

    private void fillMaterialNames(List<ProjectMaterialRequisitionRespVO> responses) {
        List<ProjectMaterialRequisitionRespVO.Item> items = responses.stream()
                .map(ProjectMaterialRequisitionRespVO::getItems).filter(Objects::nonNull)
                .flatMap(List::stream).collect(Collectors.toList());
        List<Long> materialIds = items.stream().map(ProjectMaterialRequisitionRespVO.Item::getMaterialId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (materialIds.isEmpty()) return;
        Map<Long, ProjectMaterialDO> materials = materialMapper.selectList(ProjectMaterialDO::getId, materialIds)
                .stream().collect(Collectors.toMap(ProjectMaterialDO::getId, Function.identity()));
        items.forEach(item -> {
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            item.setMaterialName(material == null ? null : material.getMaterialName());
            item.setUnit(material == null ? null : material.getUnit());
            item.setSpecModel(material == null ? null : material.getSpecModel());
        });
    }
}
