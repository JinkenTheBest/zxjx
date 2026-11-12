package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.stream.Collectors;

/** 仅为已授权的出入库响应批量补关联名称，保留原产品快照和确认事实。 */
@Component
public class ProjectWarehouseResponseAssembler {

    @Resource
    private ProjectResponseNameAssembler projectResponseNameAssembler;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ProjectMaterialMapper materialMapper;
    @Resource
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Resource
    private ProjectProductOutboundItemMapper outboundItemMapper;

    public ProjectProductInboundRespVO fillInbound(ProjectProductInboundRespVO response) {
        if (response != null) fillInbound(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectProductInboundRespVO> fillInbound(PageResult<ProjectProductInboundRespVO> page) {
        if (page != null) fillInbound(page.getList());
        return page;
    }

    public List<ProjectProductInboundRespVO> fillInbound(List<ProjectProductInboundRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        projectResponseNameAssembler.fill(responses);
        Set<Long> userIds = new LinkedHashSet<>();
        Set<Long> materialIds = new LinkedHashSet<>();
        Set<Long> acceptanceIds = new LinkedHashSet<>();
        for (ProjectProductInboundRespVO response : responses) {
            if (response == null) continue;
            if (response.getConfirmUserId() != null) userIds.add(response.getConfirmUserId());
            if (response.getItems() == null) continue;
            for (ProjectProductInboundRespVO.Item item : response.getItems()) {
                if (item == null) continue;
                if (item.getMaterialId() != null) materialIds.add(item.getMaterialId());
                if (item.getAcceptanceRecordId() != null) acceptanceIds.add(item.getAcceptanceRecordId());
            }
        }
        Map<Long, String> userNames = getUserNames(userIds);
        Map<Long, String> materialNames = getMaterialNames(materialIds);
        Map<Long, String> acceptanceNos = getAcceptanceNos(acceptanceIds);
        for (ProjectProductInboundRespVO response : responses) {
            if (response == null) continue;
            response.setConfirmUserName(userNames.get(response.getConfirmUserId()));
            if (response.getItems() == null) continue;
            for (ProjectProductInboundRespVO.Item item : response.getItems()) {
                if (item == null) continue;
                item.setMaterialName(materialNames.get(item.getMaterialId()));
                item.setAcceptanceNo(acceptanceNos.get(item.getAcceptanceRecordId()));
            }
        }
        return responses;
    }

    public ProjectProductOutboundRespVO fillOutbound(ProjectProductOutboundRespVO response) {
        if (response != null) fillOutbound(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectProductOutboundRespVO> fillOutbound(PageResult<ProjectProductOutboundRespVO> page) {
        if (page != null) {
            fillOutbound(page.getList());
            List<Long> ids = page.getList().stream().filter(Objects::nonNull)
                    .map(ProjectProductOutboundRespVO::getId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
            if (!ids.isEmpty()) {
                Map<Long, List<ProjectProductOutboundItemDO>> items = outboundItemMapper.selectWarehouseSnapshotsByOutboundIds(ids)
                        .stream().collect(Collectors.groupingBy(ProjectProductOutboundItemDO::getOutboundId));
                for (ProjectProductOutboundRespVO response : page.getList()) {
                    if (response == null || !items.containsKey(response.getId())) continue;
                    List<ProjectProductOutboundItemDO> snapshots = items.get(response.getId());
                    response.setWarehouseName(snapshots.stream().map(ProjectProductOutboundItemDO::getWarehouseName)
                            .filter(name -> name != null && !name.trim().isEmpty()).distinct().collect(Collectors.joining("、")));
                    response.setWarehouseCode(snapshots.stream().map(ProjectProductOutboundItemDO::getWarehouseCode)
                            .filter(code -> code != null && !code.trim().isEmpty()).distinct().collect(Collectors.joining("、")));
                }
            }
        }
        return page;
    }

    public List<ProjectProductOutboundRespVO> fillOutbound(List<ProjectProductOutboundRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        projectResponseNameAssembler.fill(responses);
        Set<Long> userIds = new LinkedHashSet<>();
        Set<Long> materialIds = new LinkedHashSet<>();
        for (ProjectProductOutboundRespVO response : responses) {
            if (response == null) continue;
            if (response.getConfirmUserId() != null) userIds.add(response.getConfirmUserId());
            if (response.getItems() == null) continue;
            for (ProjectProductOutboundRespVO.Item item : response.getItems()) {
                if (item == null) continue;
                if (item.getMaterialId() != null) materialIds.add(item.getMaterialId());
            }
        }
        Map<Long, String> userNames = getUserNames(userIds);
        Map<Long, String> materialNames = getMaterialNames(materialIds);
        for (ProjectProductOutboundRespVO response : responses) {
            if (response == null) continue;
            response.setConfirmUserName(userNames.get(response.getConfirmUserId()));
            if (response.getItems() == null) continue;
            for (ProjectProductOutboundRespVO.Item item : response.getItems()) {
                if (item == null) continue;
                item.setMaterialName(materialNames.get(item.getMaterialId()));
            }
        }
        return responses;
    }

    private Map<Long, String> getUserNames(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        Map<Long, String> names = new LinkedHashMap<>();
        for (AdminUserRespDTO user : adminUserApi.getUserList(ids)) {
            names.put(user.getId(), user.getNickname());
        }
        return names;
    }

    private Map<Long, String> getMaterialNames(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        Map<Long, String> names = new LinkedHashMap<>();
        for (ProjectMaterialDO material : materialMapper.selectBatchIds(ids)) {
            names.put(material.getId(), material.getMaterialName());
        }
        return names;
    }

    private Map<Long, String> getAcceptanceNos(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        Map<Long, String> numbers = new LinkedHashMap<>();
        for (ProjectAcceptanceRecordDO acceptance : acceptanceRecordMapper.selectBatchIds(ids)) {
            numbers.put(acceptance.getId(), acceptance.getAcceptanceNo());
        }
        return numbers;
    }

}
