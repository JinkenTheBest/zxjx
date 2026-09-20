package cn.iocoder.yudao.module.project.service.print.adapter;

import java.util.Set;

/**
 * Explicit whitelist and data access boundary for a printable business object.
 */
public interface ProjectPrintObjectAdapter {

    String getObjectCode();

    Set<String> getFixedFieldCodes();

    /**
     * @return field data, or {@code null} when the business record does not exist
     */
    ProjectPrintFieldData loadFieldData(Long bizId);

}
