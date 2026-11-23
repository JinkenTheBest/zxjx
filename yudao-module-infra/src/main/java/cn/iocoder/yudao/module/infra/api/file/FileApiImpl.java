package cn.iocoder.yudao.module.infra.api.file;

import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;

/**
 * 文件 API 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class FileApiImpl implements FileApi {

    @Resource
    private FileService fileService;

    @Override
    public String createFile(byte[] content, String name, String directory, String type) {
        return fileService.createFile(content, name, directory, type);
    }

    @Override
    public FileValidationRespDTO validateFile(String url, String name, String type, Long size) {
        FileDO file = fileService.validateFile(url, name, type, size);
        if (file == null) {
            return null;
        }
        return FileValidationRespDTO.builder().id(file.getId()).name(file.getName())
                .url(file.getUrl()).type(file.getType()).size(file.getSize()).build();
    }

    @Override
    public FileValidationRespDTO findUploadedFile(String url, String name, Long userId) {
        FileDO file = fileService.findUploadedFile(url, name, userId);
        if (file == null) {
            return null;
        }
        return FileValidationRespDTO.builder().id(file.getId()).name(file.getName())
                .url(file.getUrl()).type(file.getType()).size(file.getSize()).build();
    }

    @Override
    public String presignGetUrl(String url, Integer expirationSeconds) {
        return fileService.presignGetUrl(url, expirationSeconds);
    }

}
