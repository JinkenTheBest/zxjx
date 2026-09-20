package cn.iocoder.yudao.module.project.service.ai;

/** Safe user-facing explanations. Never expose raw upstream responses or credentials. */
public final class ProjectAiFailureMessages {

    private ProjectAiFailureMessages() { }

    public static String describe(String code) {
        if (code == null) return "";
        switch (code) {
            case "AI_QUOTA_EXHAUSTED":
                return "模型可用额度不足，请在百炼检查当前模型额度及仅使用免费额度设置。";
            case "AI_CREDENTIAL_INVALID":
                return "模型访问凭据无效或无访问权限，请检查 Qwen 配置。";
            case "AI_CREDENTIAL_MISSING":
                return "尚未配置可用的 Qwen 凭据，请先保存并连接。";
            case "AI_MODEL_UNAVAILABLE":
                return "当前模型或接口不可用，请检查 API Host、模型名称及开通权限。";
            case "AI_REQUEST_TIMEOUT":
                return "连接模型超时或网络不可达，请检查连接后重新分析。";
            case "AI_RESPONSE_INVALID":
                return "模型返回的建议格式不符合要求，未采用该结果，请重新分析。";
            case "AI_FACTS_INVALID":
                return "分析依据不符合输入要求，管理建议未生成，请联系管理员检查分析数据。";
            case "AI_RATE_LIMITED":
                return "模型请求过于频繁，请稍后重新分析。";
            case "ANALYZER_UNAVAILABLE":
                return "该分析模块尚未接入，暂不能生成结论。";
            case "ANALYZER_FAILED":
            case "REPORT_ANALYSIS_FAILED":
                return "该项分析执行失败，请联系管理员根据本次运行记录检查原因。";
            case "SNAPSHOT_EXECUTION_FAILED":
                return "本次分析执行或保存失败，请根据运行编号检查后端日志。";
            default:
                return "管理建议生成失败，请联系管理员根据本次运行记录检查模型连接。";
        }
    }
}
