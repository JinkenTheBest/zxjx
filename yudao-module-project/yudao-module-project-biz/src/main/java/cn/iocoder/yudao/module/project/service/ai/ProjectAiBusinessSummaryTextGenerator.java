package cn.iocoder.yudao.module.project.service.ai;

/**
 * Optional language-summary boundary. Implementations, including Qwen, receive facts only.
 */
@FunctionalInterface
public interface ProjectAiBusinessSummaryTextGenerator {

    String generate(ProjectAiBusinessSummaryFacts facts);

}
