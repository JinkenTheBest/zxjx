package cn.iocoder.yudao.module.project.service.config;

import java.util.Map;

public interface ProjectCustomIndexService {

    void refreshIndex(String objectCode, Long dataId, Map<String, Object> customData);

    void deleteIndex(String objectCode, Long dataId);

}
