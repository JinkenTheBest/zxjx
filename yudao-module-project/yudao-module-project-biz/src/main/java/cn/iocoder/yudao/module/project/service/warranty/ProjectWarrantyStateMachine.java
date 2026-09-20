package cn.iocoder.yudao.module.project.service.warranty;

import cn.hutool.core.util.StrUtil;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure warranty and after-sales state policy. Persistence and API orchestration remain outside this class.
 */
public final class ProjectWarrantyStateMachine {

    public enum WarrantyStatus {
        NOT_STARTED, ACTIVE, EXPIRED
    }

    public enum AfterSaleStatus {
        NONE, OPEN, PROCESSING, RESOLVED, CLOSED
    }

    public State start(Long projectId, Long signoffId, LocalDate warrantyStartDate,
            LocalDate warrantyEndDate, LocalDate asOf) {
        require(projectId != null, "projectId不能为空");
        require(signoffId != null, "signoffId不能为空");
        require(warrantyStartDate != null, "质保开始日期不能为空");
        require(warrantyEndDate != null, "质保结束日期不能为空");
        require(asOf != null, "核算日期不能为空");
        require(!warrantyEndDate.isBefore(warrantyStartDate), "质保结束日期不能早于开始日期");
        WarrantyStatus warrantyStatus = asOf.isBefore(warrantyStartDate)
                ? WarrantyStatus.NOT_STARTED
                : asOf.isAfter(warrantyEndDate) ? WarrantyStatus.EXPIRED : WarrantyStatus.ACTIVE;
        return new State(projectId, signoffId, warrantyStartDate, warrantyEndDate, warrantyStatus,
                AfterSaleStatus.NONE, null, null, Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
    }

    public State openCase(State current, Long operatorUserId, Long responsibleUserId,
            String problem, List<String> attachmentRefs, LocalDateTime at) {
        require(current != null, "质保状态不能为空");
        require(operatorUserId != null, "操作人不能为空");
        require(responsibleUserId != null, "责任人不能为空");
        require(StrUtil.isNotBlank(problem), "问题不能为空");
        require(at != null, "操作时间不能为空");
        require(current.warrantyStatus == WarrantyStatus.ACTIVE, "当前不在质保期内");
        require(current.afterSaleStatus == AfterSaleStatus.NONE, "当前售后状态不允许新建问题");
        List<String> attachments = copy(attachmentRefs);
        return current.copy(AfterSaleStatus.OPEN, responsibleUserId, problem, attachments,
                current.handlingRecords, append(current.history,
                        new HistoryEntry("OPEN_CASE", operatorUserId, at, problem)));
    }

    public State startHandling(State current, Long operatorUserId, String content,
            List<String> attachmentRefs, LocalDateTime at) {
        requireHandling(current, operatorUserId, content, at, AfterSaleStatus.OPEN);
        return appendHandling(current, operatorUserId, content, attachmentRefs, at,
                AfterSaleStatus.PROCESSING, "START_HANDLING");
    }

    public State resolve(State current, Long operatorUserId, String content,
            List<String> attachmentRefs, LocalDateTime at) {
        requireHandling(current, operatorUserId, content, at, AfterSaleStatus.PROCESSING);
        return appendHandling(current, operatorUserId, content, attachmentRefs, at,
                AfterSaleStatus.RESOLVED, "RESOLVE_CASE");
    }

    public State close(State current, Long operatorUserId, LocalDateTime at) {
        require(current != null, "质保状态不能为空");
        require(operatorUserId != null, "操作人不能为空");
        require(at != null, "操作时间不能为空");
        require(current.afterSaleStatus == AfterSaleStatus.RESOLVED, "当前售后状态不允许关闭");
        return current.copy(AfterSaleStatus.CLOSED, current.responsibleUserId, current.problem,
                current.attachmentRefs, current.handlingRecords,
                append(current.history, new HistoryEntry("CLOSE_CASE", operatorUserId, at, null)));
    }

    static State restore(Long projectId, Long signoffId, LocalDate warrantyStartDate,
            LocalDate warrantyEndDate, WarrantyStatus warrantyStatus, AfterSaleStatus afterSaleStatus,
            Long responsibleUserId, String problem, List<String> attachmentRefs,
            List<HandlingRecord> handlingRecords, List<HistoryEntry> history) {
        require(projectId != null, "projectId不能为空");
        require(signoffId != null, "signoffId不能为空");
        require(warrantyStartDate != null, "质保开始日期不能为空");
        require(warrantyEndDate != null, "质保结束日期不能为空");
        require(warrantyStatus != null, "质保状态不能为空");
        require(afterSaleStatus != null, "售后状态不能为空");
        return new State(projectId, signoffId, warrantyStartDate, warrantyEndDate, warrantyStatus,
                afterSaleStatus, responsibleUserId, problem, attachmentRefs,
                handlingRecords == null ? Collections.emptyList() : handlingRecords,
                history == null ? Collections.emptyList() : history);
    }

    private State appendHandling(State current, Long operatorUserId, String content,
            List<String> attachmentRefs, LocalDateTime at, AfterSaleStatus nextStatus, String action) {
        List<String> attachments = new ArrayList<>(current.attachmentRefs);
        attachments.addAll(copy(attachmentRefs));
        HandlingRecord record = new HandlingRecord(operatorUserId, content, copy(attachmentRefs), at);
        List<HandlingRecord> handlingRecords = new ArrayList<>(current.handlingRecords);
        handlingRecords.add(record);
        return current.copy(nextStatus, current.responsibleUserId, current.problem, attachments,
                handlingRecords, append(current.history,
                        new HistoryEntry(action, operatorUserId, at, content)));
    }

    private void requireHandling(State current, Long operatorUserId, String content,
            LocalDateTime at, AfterSaleStatus expectedStatus) {
        require(current != null, "质保状态不能为空");
        require(operatorUserId != null, "操作人不能为空");
        require(StrUtil.isNotBlank(content), "处理记录不能为空");
        require(at != null, "操作时间不能为空");
        if (current.afterSaleStatus != expectedStatus) {
            throw new IllegalStateException("当前售后状态不允许该操作");
        }
    }

    private static List<String> copy(List<String> values) {
        return values == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(values));
    }

    private static <T> List<T> append(List<T> values, T value) {
        List<T> result = new ArrayList<>(values);
        result.add(value);
        return Collections.unmodifiableList(result);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static final class State {
        private final Long projectId;
        private final Long signoffId;
        private final LocalDate warrantyStartDate;
        private final LocalDate warrantyEndDate;
        private final WarrantyStatus warrantyStatus;
        private final AfterSaleStatus afterSaleStatus;
        private final Long responsibleUserId;
        private final String problem;
        private final List<String> attachmentRefs;
        private final List<HandlingRecord> handlingRecords;
        private final List<HistoryEntry> history;

        private State(Long projectId, Long signoffId, LocalDate warrantyStartDate, LocalDate warrantyEndDate,
                WarrantyStatus warrantyStatus, AfterSaleStatus afterSaleStatus, Long responsibleUserId,
                String problem, List<String> attachmentRefs, List<HandlingRecord> handlingRecords,
                List<HistoryEntry> history) {
            this.projectId = projectId;
            this.signoffId = signoffId;
            this.warrantyStartDate = warrantyStartDate;
            this.warrantyEndDate = warrantyEndDate;
            this.warrantyStatus = warrantyStatus;
            this.afterSaleStatus = afterSaleStatus;
            this.responsibleUserId = responsibleUserId;
            this.problem = problem;
            this.attachmentRefs = ProjectWarrantyStateMachine.copy(attachmentRefs);
            this.handlingRecords = Collections.unmodifiableList(new ArrayList<>(handlingRecords));
            this.history = Collections.unmodifiableList(new ArrayList<>(history));
        }

        private State copy(AfterSaleStatus afterSaleStatus, Long responsibleUserId, String problem,
                List<String> attachmentRefs, List<HandlingRecord> handlingRecords, List<HistoryEntry> history) {
            return new State(projectId, signoffId, warrantyStartDate, warrantyEndDate, warrantyStatus,
                    afterSaleStatus, responsibleUserId, problem, attachmentRefs, handlingRecords, history);
        }

        public Long getProjectId() { return projectId; }
        public Long getSignoffId() { return signoffId; }
        public LocalDate getWarrantyStartDate() { return warrantyStartDate; }
        public LocalDate getWarrantyEndDate() { return warrantyEndDate; }
        public WarrantyStatus getWarrantyStatus() { return warrantyStatus; }
        public AfterSaleStatus getAfterSaleStatus() { return afterSaleStatus; }
        public Long getResponsibleUserId() { return responsibleUserId; }
        public String getProblem() { return problem; }
        public List<String> getAttachmentRefs() { return attachmentRefs; }
        public List<HandlingRecord> getHandlingRecords() { return handlingRecords; }
        public List<HistoryEntry> getHistory() { return history; }
    }

    public static final class HandlingRecord {
        private final Long operatorUserId;
        private final String content;
        private final List<String> attachmentRefs;
        private final LocalDateTime at;

        HandlingRecord(Long operatorUserId, String content, List<String> attachmentRefs, LocalDateTime at) {
            this.operatorUserId = operatorUserId;
            this.content = content;
            this.attachmentRefs = copy(attachmentRefs);
            this.at = at;
        }

        public Long getOperatorUserId() { return operatorUserId; }
        public String getContent() { return content; }
        public List<String> getAttachmentRefs() { return attachmentRefs; }
        public LocalDateTime getAt() { return at; }
    }

    public static final class HistoryEntry {
        private final String action;
        private final Long operatorUserId;
        private final LocalDateTime at;
        private final String content;

        HistoryEntry(String action, Long operatorUserId, LocalDateTime at, String content) {
            this.action = action;
            this.operatorUserId = operatorUserId;
            this.at = at;
            this.content = content;
        }

        public String getAction() { return action; }
        public Long getOperatorUserId() { return operatorUserId; }
        public LocalDateTime getAt() { return at; }
        public String getContent() { return content; }
    }
}
