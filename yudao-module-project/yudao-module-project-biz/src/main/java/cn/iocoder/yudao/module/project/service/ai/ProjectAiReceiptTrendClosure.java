package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;

import java.util.Locale;

final class ProjectAiReceiptTrendClosure {

    static final String REPORT_CODE = "receipt_trend";
    static final String MESSAGE = "AI回款趋势分析已停用";
    private static final Long REPORT_BIZ_ID = 10L;
    private static final String REPORT_TRIGGER = "report_summary_" + REPORT_CODE;

    private ProjectAiReceiptTrendClosure() {
    }

    static boolean matchesTask(String bizType, Long bizId, String triggerType) {
        if (!ProjectBizTypeConstants.REPORT.equals(bizType)) {
            return false;
        }
        if (REPORT_BIZ_ID.equals(bizId)) {
            return true;
        }
        String normalizedTrigger = triggerType == null ? ""
                : triggerType.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return REPORT_TRIGGER.equals(normalizedTrigger) || normalizedTrigger.startsWith(REPORT_TRIGGER + "_");
    }

}
