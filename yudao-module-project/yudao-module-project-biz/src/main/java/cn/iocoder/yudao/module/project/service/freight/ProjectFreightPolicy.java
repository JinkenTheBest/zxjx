package cn.iocoder.yudao.module.project.service.freight;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.ProjectFreightCreateReqVO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 确定性的运费金额/完整性规则，不承担存取或权限。 */
final class ProjectFreightPolicy {
    private ProjectFreightPolicy() { }
    static void validate(ProjectFreightCreateReqVO req) {
        if (req == null) fail("提交内容不能为空");
        if (req.getRequestId() == null || req.getRequestId().trim().isEmpty() || req.getRequestId().length() > 64)
            fail("提交标识不能为空且最多64个字符");
        if (req.getOccurDate() == null) fail("请选择发生日期");
        if (!"INBOUND".equals(req.getDirection()) && !"OUTBOUND".equals(req.getDirection())) fail("请选择回厂或出厂");
        if (req.getAttachmentUrls() != null
                && req.getAttachmentUrls().stream().anyMatch(url -> url == null || url.trim().isEmpty()))
            fail("凭据附件地址不能为空");
        amount(req.getTotalAmount());
        if (req.getAllocations() == null || req.getAllocations().isEmpty()) fail("至少选择一个项目并填写分配金额");
        Set<Long> ids = new HashSet<>();
        BigDecimal sum = BigDecimal.ZERO;
        for (ProjectFreightCreateReqVO.Allocation item : req.getAllocations()) {
            if (item == null || item.getProjectId() == null || item.getProjectId() <= 0) fail("分配项目不能为空");
            if (!ids.add(item.getProjectId())) fail("同一项目不能重复分配，请合并金额");
            amount(item.getAllocatedAmount());
            taxRate(item.getTaxRate());
            sum = sum.add(item.getAllocatedAmount());
        }
        if (sum.compareTo(req.getTotalAmount()) != 0) fail("项目分配合计必须等于运费总额");
    }
    static BigDecimal taxRate(BigDecimal value) {
        return ProjectTaxMoney.rate(value, "运费提交失败");
    }
    private static void amount(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 2
                || value.compareTo(new BigDecimal("9999999999999999.99")) > 0)
            fail("金额必须非负且最多16位整数和2位小数");
    }
    private static void fail(String reason) { throw invalidParamException("运费提交失败：" + reason); }
}
