package cn.iocoder.yudao.module.infra.framework.file.core.s3;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class S3FileClientUploadTest {

    @Test
    void reportsUnknownAccessKeyWithoutExposingProviderDetails() throws ReflectiveOperationException {
        S3FileClient uploader = uploaderWithFailure(storageError("InvalidAccessKeyId", 403));

        ServiceException error = assertThrows(ServiceException.class,
                () -> uploader.upload(new byte[] {1}, "example.txt", "text/plain"));

        assertEquals("文件上传失败：存储服务拒绝了访问凭据，请联系管理员检查主存储配置", error.getMessage());
    }

    @Test
    void preservesUnrelatedStorageFailuresForNormalErrorHandling() throws ReflectiveOperationException {
        S3Exception storageFailure = storageError("NoSuchBucket", 404);
        S3FileClient uploader = uploaderWithFailure(storageFailure);

        assertSame(storageFailure, assertThrows(S3Exception.class,
                () -> uploader.upload(new byte[] {1}, "example.txt", "text/plain")));
    }

    private S3FileClient uploaderWithFailure(S3Exception storageFailure) throws ReflectiveOperationException {
        S3FileClientConfig config = new S3FileClientConfig();
        config.setBucket("test-bucket");
        S3FileClient uploader = new S3FileClient(1L, config);
        S3Client client = (S3Client) Proxy.newProxyInstance(S3Client.class.getClassLoader(),
                new Class<?>[] {S3Client.class}, (proxy, method, args) -> {
                    if ("putObject".equals(method.getName())) {
                        throw storageFailure;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        Field clientField = S3FileClient.class.getDeclaredField("client");
        clientField.setAccessible(true);
        clientField.set(uploader, client);
        return uploader;
    }

    private S3Exception storageError(String code, int status) {
        return (S3Exception) S3Exception.builder().statusCode(status)
                .awsErrorDetails(AwsErrorDetails.builder().errorCode(code).build()).build();
    }
}
