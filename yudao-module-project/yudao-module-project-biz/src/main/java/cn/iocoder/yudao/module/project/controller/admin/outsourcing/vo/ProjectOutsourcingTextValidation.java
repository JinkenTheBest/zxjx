package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

final class ProjectOutsourcingTextValidation {

    private ProjectOutsourcingTextValidation() {
    }

    static boolean hasAtMostTrimmedCodePoints(String value, int maxCodePoints) {
        if (value == null) {
            return true;
        }
        String normalized = value.trim();
        return normalized.codePointCount(0, normalized.length()) <= maxCodePoints;
    }

}
