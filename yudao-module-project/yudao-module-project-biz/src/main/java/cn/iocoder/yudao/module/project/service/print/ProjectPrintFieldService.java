package cn.iocoder.yudao.module.project.service.print;

import java.util.List;
import java.util.Map;

public interface ProjectPrintFieldService {

    void validateFields(String objectCode, List<String> fieldCodes);

    Map<String, Object> resolveFields(String objectCode, Long bizId, List<String> fieldCodes);

}
