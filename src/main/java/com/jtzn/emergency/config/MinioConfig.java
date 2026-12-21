package com.jtzn.emergency.config;

import io.minio.MinioClient;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * MinIO 对象存储配置：绑定 emergency.file.minio.*。
 * <p>
 * 只做配置绑定与客户端惰性构建，不发起任何网络请求：dev 环境走本地磁盘时不会触碰对象存储，
 * 也不会因缺少 MinIO 配置导致启动失败。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "emergency.file.minio")
public class MinioConfig {

    /** 服务地址，如 http://192.168.21.65:9000 */
    private String endpoint;

    /** 访问密钥 */
    private String accessKey;

    /** 访问密钥密码 */
    private String secretKey;

    /** 存储桶，首次上传时自动创建 */
    private String bucket = "emergency";

    /** 区域，Silo / MinIO 默认 us-east-1 即可 */
    private String region = "us-east-1";

    /** SDK 客户端，惰性构建后复用 */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private volatile MinioClient client;

    /**
     * 获取 SDK 客户端，首次调用时构建，之后复用同一实例。
     *
     * @return MinIO 客户端
     */
    public MinioClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    MinioClient.Builder builder = MinioClient.builder()
                            .endpoint(endpoint)
                            .credentials(accessKey, secretKey);
                    if (StringUtils.hasText(region)) {
                        builder.region(region);
                    }
                    client = builder.build();
                }
            }
        }
        return client;
    }
}
