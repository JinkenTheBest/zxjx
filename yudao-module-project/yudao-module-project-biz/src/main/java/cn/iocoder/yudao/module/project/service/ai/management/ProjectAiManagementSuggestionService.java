package cn.iocoder.yudao.module.project.service.ai.management;

import java.util.List;
import java.util.Map;

public interface ProjectAiManagementSuggestionService {

    Result generate(Request request);

    enum Status {
        SUCCESS,
        DEGRADED
    }

    final class Request {

        private final String bizType;
        private final Map<String, Object> facts;

        public Request(String bizType, Map<String, Object> facts) {
            this.bizType = bizType;
            this.facts = facts;
        }

        public String getBizType() {
            return bizType;
        }

        public Map<String, Object> getFacts() {
            return facts;
        }
    }

    final class Result {

        private final Status status;
        private final List<Suggestion> suggestions;
        private final String modelName;
        private final String failureCode;

        Result(Status status, List<Suggestion> suggestions, String modelName, String failureCode) {
            this.status = status;
            this.suggestions = suggestions;
            this.modelName = modelName;
            this.failureCode = failureCode;
        }

        public Status getStatus() {
            return status;
        }

        public List<Suggestion> getSuggestions() {
            return suggestions;
        }

        public String getModelName() {
            return modelName;
        }

        public String getFailureCode() {
            return failureCode;
        }
    }

    final class Suggestion {

        private final String actionCode;
        private final String priority;
        private final String text;

        Suggestion(String actionCode, String priority, String text) {
            this.actionCode = actionCode;
            this.priority = priority;
            this.text = text;
        }

        public String getActionCode() {
            return actionCode;
        }

        public String getPriority() {
            return priority;
        }

        public String getText() {
            return text;
        }
    }

}
