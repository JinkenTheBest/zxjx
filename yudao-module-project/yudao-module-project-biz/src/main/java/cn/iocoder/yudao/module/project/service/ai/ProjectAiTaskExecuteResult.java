package cn.iocoder.yudao.module.project.service.ai;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

@Data
@Accessors(chain = true)
public class ProjectAiTaskExecuteResult {

    private int selectedCount;

    private int successCount;

    private int failedCount;

    private int skippedCount;

    private List<String> failureMessages = new ArrayList<>();

    public void incrementSuccessCount() {
        successCount++;
    }

    public void incrementFailedCount() {
        failedCount++;
    }

    public void incrementSkippedCount() {
        skippedCount++;
    }

    public void addFailureMessage(String failureMessage) {
        failureMessages.add(failureMessage);
    }

}
