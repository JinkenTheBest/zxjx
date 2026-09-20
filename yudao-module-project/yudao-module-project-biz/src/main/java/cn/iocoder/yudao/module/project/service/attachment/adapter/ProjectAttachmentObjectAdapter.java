package cn.iocoder.yudao.module.project.service.attachment.adapter;

/**
 * Resolves an approved business object to its owning project.
 */
public interface ProjectAttachmentObjectAdapter {

    String getObjectCode();

    Long findProjectId(Long bizId);

}
