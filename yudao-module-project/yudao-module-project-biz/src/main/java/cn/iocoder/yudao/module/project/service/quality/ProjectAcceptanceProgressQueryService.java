package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceProgressDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只读取已授权申请关联的本轮事实；不回写历史状态，也不扩大关联数据权限。 */
@Service
@Slf4j
public class ProjectAcceptanceProgressQueryService {
    @Resource private ProjectAcceptanceRecordMapper recordMapper;
    @Resource private ProjectProductInboundItemMapper inboundItemMapper;
    @Resource private ProjectReworkRecordMapper reworkMapper;

    @Transactional(readOnly = true)
    public void fill(List<ProjectAcceptanceApplicationRespVO> applications) {
        if (applications == null || applications.isEmpty()) return;
        try { query(applications); }
        catch (ServiceException failure) {
            log.warn("验收当前进度读取失败：{}", failure.getMessage());
            throw failure;
        } catch (RuntimeException failure) {
            log.error("验收当前进度读取失败：关联入库或返工数据异常", failure);
            throw invalidParamException("验收当前进度读取失败：关联数据读取异常，请稍后重试");
        }
    }

    private void query(List<ProjectAcceptanceApplicationRespVO> applications) {
        Set<Long> ids = applications.stream().map(ProjectAcceptanceApplicationRespVO::getAcceptanceRecordId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProjectAcceptanceRecordDO> records = new HashMap<>();
        Map<Long, BigDecimal> inbound = new HashMap<>();
        Map<Long, ProjectReworkRecordDO> reworks = new HashMap<>();
        if (!ids.isEmpty()) {
            for (ProjectAcceptanceRecordDO record : recordMapper.selectBatchIds(ids)) records.put(record.getId(), record);
            for (ProjectProductInboundItemDO item : inboundItemMapper.selectConfirmedQtyByAcceptanceRecordIds(ids)) {
                if (item.getQty() == null) throw invalidParamException("验收当前进度读取失败：入库数量缺失");
                inbound.put(item.getAcceptanceRecordId(), item.getQty());
            }
            for (ProjectReworkRecordDO rework : reworkMapper.selectList(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                    .in(ProjectReworkRecordDO::getAcceptanceId, ids))) {
                // 同轮多个返工关联不能任意挑选，避免把不完整的数据显示为完成。
                if (reworks.put(rework.getAcceptanceId(), rework) != null)
                    throw invalidParamException("验收当前进度读取失败：同轮返工关联不唯一");
            }
        }
        for (ProjectAcceptanceApplicationRespVO application : applications) {
            ProjectAcceptanceProgressDTO progress = new ProjectAcceptanceProgressDTO();
            progress.setInboundStatus("unavailable");
            progress.setReworkStatus("unavailable");
            application.setCurrentProgress(progress);
            Long recordId = application.getAcceptanceRecordId();
            if (recordId == null) {
                String state = "canceled".equals(application.getStatus()) ? "canceled" : "pending_inspection";
                progress.setInboundStatus(state); progress.setReworkStatus(state);
                continue;
            }
            ProjectAcceptanceRecordDO record = records.get(recordId);
            if (record == null || !Objects.equals(record.getProjectId(), application.getProjectId())) continue;
            if ("voided".equals(record.getStatus())) {
                progress.setInboundStatus("voided"); progress.setReworkStatus("voided"); continue;
            }
            BigDecimal qualified = record.getQualifiedQty(), unqualified = record.getUnqualifiedQty();
            BigDecimal received = inbound.getOrDefault(recordId, BigDecimal.ZERO);
            if (qualified == null || unqualified == null || qualified.signum() < 0 || unqualified.signum() < 0
                    || received.signum() < 0 || received.compareTo(qualified) > 0)
                throw invalidParamException("验收当前进度读取失败：合格数量或已入库数量异常");
            progress.setQualifiedQty(qualified); progress.setInboundQty(received);
            progress.setInboundStatus(qualified.signum() == 0 ? "not_required" : received.signum() == 0 ? "pending"
                    : received.compareTo(qualified) == 0 ? "completed" : "partial");
            if (unqualified.signum() == 0) {
                progress.setReworkStatus("not_required");
            } else {
                // 复验申请的reworkId可能指向上一轮来源，必须按本轮验收记录定位新返工。
                ProjectReworkRecordDO rework = reworks.get(recordId);
                if (rework != null && Objects.equals(rework.getProjectId(), application.getProjectId())
                        && ProjectReworkStatusEnum.isValid(rework.getStatus())) progress.setReworkStatus(rework.getStatus());
            }
        }
    }
}
