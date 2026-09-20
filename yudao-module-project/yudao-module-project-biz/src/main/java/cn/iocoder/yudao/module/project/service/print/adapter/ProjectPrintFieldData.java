package cn.iocoder.yudao.module.project.service.print.adapter;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * Field values loaded by a print object adapter.
 */
@Getter
@AllArgsConstructor
public class ProjectPrintFieldData {

    private final Map<String, Object> fixedFields;

    private final Map<String, Object> customFields;

}
