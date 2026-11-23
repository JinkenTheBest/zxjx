package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostCreateReqVO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import java.math.BigDecimal;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

final class ProjectCompanyCostPolicy {
    private ProjectCompanyCostPolicy() { }
    static void validate(ProjectCompanyCostCreateReqVO req) {
        if (req == null) fail("提交内容不能为空");
        if (req.getRequestId() == null || req.getRequestId().trim().isEmpty() || req.getRequestId().length() > 64)
            fail("提交标识不能为空且最多64个字符");
        if (req.getOccurDate() == null) fail("请选择费用日期");
        if (req.getCostType() == null || req.getCostType().trim().isEmpty()) fail("请填写费用类型");
        BigDecimal amount = req.getAmount();
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > ProjectTaxMoney.DETAIL_SCALE
                || amount.compareTo(new BigDecimal("10000000000000000")) >= 0)
            fail("金额必须非负且最多16位整数和8位小数");
    }
    private static void fail(String reason) { throw invalidParamException("公司成本提交失败：" + reason); }
}
