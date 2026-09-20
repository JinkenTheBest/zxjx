package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectApprovalStatusEnum implements ArrayValuable<String> {

    DRAFT("draft", "草稿"),
    SUBMITTED("submitted", "已提交"),
    PROCESSING("processing", "审批中"),
    APPROVED("approved", "已通过"),
    CONFIRMED("confirmed", "已确认"),
    REJECTED("rejected", "已驳回"),
    WITHDRAWN("withdrawn", "已撤回"),
    CANCELED("canceled", "已取消"),
    SUPERSEDED("superseded", "已废弃"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectApprovalStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    public static boolean isValid(String status) {
        return Arrays.stream(values()).anyMatch(item -> item.status.equals(status));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
