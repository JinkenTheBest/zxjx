package cn.iocoder.yudao.module.project.service.warranty;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 补齐已授权售后记录名称；历史只复制后补展示字段，不改持久记录和动作。 */
@Component
public class ProjectWarrantyResponseAssembler {

    @Resource
    private ProjectDeliverySignoffMapper deliverySignoffMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public ProjectWarrantyRespVO fill(ProjectWarrantyRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectWarrantyRespVO> fill(PageResult<ProjectWarrantyRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    public List<ProjectWarrantyRespVO> fill(List<ProjectWarrantyRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<Long> signoffIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectWarrantyRespVO::getSignoffId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, ProjectDeliverySignoffDO> signoffs = signoffIds.isEmpty() ? Collections.emptyMap()
                : deliverySignoffMapper.selectBatchIds(signoffIds).stream()
                .collect(Collectors.toMap(ProjectDeliverySignoffDO::getId, Function.identity()));
        Set<Long> userIds = new LinkedHashSet<>();
        for (ProjectWarrantyRespVO response : responses) {
            if (response == null) continue;
            if (response.getResponsibleUserId() != null) userIds.add(response.getResponsibleUserId());
            collectOperators(response.getHandlingRecords(), userIds);
            collectOperators(response.getHistory(), userIds);
        }
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(new ArrayList<>(userIds));
        for (ProjectWarrantyRespVO response : responses) {
            if (response == null) continue;
            ProjectDeliverySignoffDO signoff = signoffs.get(response.getSignoffId());
            response.setSignoffNo(signoff != null && response.getProjectId() != null
                    && Objects.equals(response.getProjectId(), signoff.getProjectId()) ? signoff.getSignoffNo() : null);
            AdminUserRespDTO user = users.get(response.getResponsibleUserId());
            response.setResponsibleUserName(user == null ? null : user.getNickname());
            response.setHandlingRecords(copyWithNames(response.getHandlingRecords(), users));
            response.setHistory(copyWithNames(response.getHistory(), users));
        }
        return responses;
    }

    private void collectOperators(List<Map<String, Object>> records, Set<Long> userIds) {
        if (records == null) return;
        for (Map<String, Object> record : records) {
            Long operatorId = operatorId(record);
            if (operatorId != null) userIds.add(operatorId);
        }
    }

    private List<Map<String, Object>> copyWithNames(List<Map<String, Object>> records,
            Map<Long, AdminUserRespDTO> users) {
        if (records == null) return null;
        List<Map<String, Object>> result = new ArrayList<>(records.size());
        for (Map<String, Object> record : records) {
            if (record == null) {
                result.add(null);
                continue;
            }
            Map<String, Object> copy = new LinkedHashMap<>(record);
            AdminUserRespDTO user = users.get(operatorId(record));
            copy.put("operatorUserName", user == null ? null : user.getNickname());
            result.add(copy);
        }
        return result;
    }

    private Long operatorId(Map<String, Object> record) {
        Object value = record == null ? null : record.get("operatorUserId");
        if (value == null) return null;
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("售后历史记录操作人编号格式无效", ex);
        }
    }
}
