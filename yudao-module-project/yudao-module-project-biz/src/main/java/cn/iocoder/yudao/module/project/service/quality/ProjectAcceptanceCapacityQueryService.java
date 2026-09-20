package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceInboundCapacityDTO;

import java.util.List;

/**
 * Read-only acceptance and inbound capacity queries.
 */
public interface ProjectAcceptanceCapacityQueryService {

    ProjectAcceptanceCapacityDTO getAcceptanceCapacity(Long projectId);

    List<ProjectAcceptanceInboundCapacityDTO> getInboundCapacityList(Long projectId);

}
