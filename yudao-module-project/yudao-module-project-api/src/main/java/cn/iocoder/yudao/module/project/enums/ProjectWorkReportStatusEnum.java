package cn.iocoder.yudao.module.project.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Project work report status.
 */
@Getter
@AllArgsConstructor
public enum ProjectWorkReportStatusEnum {

    NORMAL("normal", "Normal"),
    REVOKED("revoked", "Revoked");

    private final String status;
    private final String name;

}
