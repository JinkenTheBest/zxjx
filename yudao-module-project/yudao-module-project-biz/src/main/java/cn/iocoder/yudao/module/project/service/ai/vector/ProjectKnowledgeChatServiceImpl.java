package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeChatResultDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ProjectKnowledgeChatServiceImpl implements ProjectKnowledgeChatService {

    public static final String NO_ACCESSIBLE_EVIDENCE =
            "There is no accessible evidence for this question.";
    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[(\\d+)]");

    private final ProjectKnowledgeRetrievalService retrievalService;
    private final ProjectQwenChatProvider chatProvider;

    @Override
    public ProjectKnowledgeChatResultDTO chat(String question, List<Long> projectIds, Integer limit) {
        List<ProjectAiVectorSearchRespDTO> evidence = retrievalService.retrieve(question, projectIds, limit);
        if (evidence.isEmpty()) {
            return new ProjectKnowledgeChatResultDTO()
                    .setEvidenceAvailable(false)
                    .setAnswer(NO_ACCESSIBLE_EVIDENCE)
                    .setCitations(Collections.<ProjectAiVectorSearchRespDTO>emptyList());
        }
        String answer = chatProvider.answer(question, Collections.unmodifiableList(evidence));
        validateCitations(answer, evidence.size());
        return new ProjectKnowledgeChatResultDTO()
                .setEvidenceAvailable(true)
                .setAnswer(answer)
                .setCitations(new ArrayList<>(evidence));
    }

    private void validateCitations(String answer, int evidenceCount) {
        if (answer == null || answer.trim().isEmpty()) {
            throw new IllegalStateException("Qwen answer cannot be blank");
        }
        Matcher matcher = CITATION_PATTERN.matcher(answer);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            int citation = Integer.parseInt(matcher.group(1));
            if (citation < 1 || citation > evidenceCount) {
                throw new IllegalStateException("Qwen answer cited inaccessible evidence: [" + citation + "]");
            }
        }
        if (!found) {
            throw new IllegalStateException("Qwen answer must cite accessible evidence");
        }
    }

}
