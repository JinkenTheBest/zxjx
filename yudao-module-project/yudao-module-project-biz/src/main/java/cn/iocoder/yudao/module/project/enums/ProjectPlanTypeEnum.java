package cn.iocoder.yudao.module.project.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectPlanTypeEnum {

    EXPENSE("expense"),
    MATERIAL("material"),
    OUTSOURCING("outsourcing");

    private final String type;

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(item -> item.type.equals(type));
    }

}
