package cn.iocoder.yudao.module.project.service.contract;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

public interface ProjectContractBindingService {

    void bind(Long contractId, Long projectId, Long operatorUserId);

    void unbind(Long projectId, String reason, Long operatorUserId);

    void transfer(Long projectId, Long targetContractId, String reason, Long operatorUserId);

    Map<Long, List<Long>> getProjectIdsByContractIds(Collection<Long> contractIds);

    Map<Long, BigDecimal> getProjectAmountsByContractIds(Collection<Long> contractIds);

}
