package cn.iocoder.yudao.module.project.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/** Acceptance application lifecycle; result records use ProjectAcceptanceStatusEnum separately. */
@Getter
@AllArgsConstructor
public enum ProjectAcceptanceApplicationStatusEnum {

    DRAFT("draft"),
    SUBMITTED("submitted"),
    PROCESSING("processing"),
    WAIT_INBOUND("wait_inbound"),
    REWORK_PENDING("rework_pending"),
    COMPLETED("completed"),
    CANCELED("canceled");

    private final String status;

    public static boolean isProcessable(String status) {
        return SUBMITTED.status.equals(status) || PROCESSING.status.equals(status);
    }

    public static boolean isTerminal(String status) {
        return Arrays.asList(WAIT_INBOUND.status, REWORK_PENDING.status,
                COMPLETED.status, CANCELED.status).contains(status);
    }
}
