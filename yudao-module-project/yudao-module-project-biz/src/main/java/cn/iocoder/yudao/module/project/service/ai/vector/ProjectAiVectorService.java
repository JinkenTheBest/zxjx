package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;

import java.util.List;

public interface ProjectAiVectorService {

    Long findDocumentId(ProjectAiVectorDocumentCreateReqDTO reqDTO);

    Long replaceDocument(ProjectAiVectorDocumentCreateReqDTO document,
                         List<ProjectAiVectorChunkCreateReqDTO> chunks);

    int deleteDocumentsMissingFromSource(Long projectId, String objectType, List<Long> retainedObjectIds);

    List<ProjectAiVectorSearchRespDTO> searchChunks(ProjectAiVectorSearchReqDTO reqDTO);

}
