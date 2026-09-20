package cn.iocoder.yudao.module.project.service.cost;

import javax.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;

public interface ProjectCostLedgerPostingService {

    Long post(@Valid ProjectCostLedgerPostReqDTO reqDTO);

    Long syncWorkReportLaborHours(Long workReportId, Long projectId,
                                   BigDecimal workHours, LocalDate occurDate);

}
