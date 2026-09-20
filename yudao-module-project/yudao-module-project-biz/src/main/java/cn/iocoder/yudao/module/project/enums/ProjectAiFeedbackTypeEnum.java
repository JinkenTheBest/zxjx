package cn.iocoder.yudao.module.project.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAiFeedbackTypeEnum {

    ADOPT("adopt"),
    IGNORE("ignore"),
    CORRECT("correct");

    private final String type;

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(item -> item.type.equals(type));
    }

}
