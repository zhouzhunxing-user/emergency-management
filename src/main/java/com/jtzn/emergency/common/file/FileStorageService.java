package com.jtzn.emergency.common.file;

import com.jtzn.emergency.config.MinioConfig;
import com.jtzn.emergency.exception.ServiceException;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * 统一文件存储：按 {@code emergency.file.storage-type} 在本地磁盘与 MinIO 对象存储之间切换。
 * <p>
 * 数据库只保存相对路径（即对象存储的 objectKey），不保存域名、桶名，换部署位置只改配置。
 * 下载始终经后端鉴权接口输出流，不开放公开桶，避免绕过附件权限校验。
 */
@Slf4j
@Service
public class FileStorageService {

    /** 存储类型：MinIO 对象存储 */
    private static final String STORAGE_MINIO = "minio";

    private static final int MAX_NAME_LENGTH = 120;

    private final MinioConfig minioConfig;

    @Value("${emergency.file.storage-type:local}")
    private String storageType;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    @Value("${emergency.file.max-bytes:10485760}")
    private long maxBytes;

    /** 存储桶是否已确认存在，避免每次上传都探测 */
    private volatile boolean bucketReady;

    public FileStorageService(MinioConfig minioConfig) {
        this.minioConfig = minioConfig;
    }

    /**
     * 保存文件到指定子目录。
     *
     * @param file 上传文件
     * @param dir  子目录，如 EVAL_EVIDENCE
     * @return 存储信息
     */
    public StoredFile store(MultipartFile file, String dir) {
        return store(file, dir, maxBytes);
    }

    /**
     * 按业务指定单文件上限保存文件，例如预案附件允许 20MB。
     *
     * @param file     上传文件
     * @param dir      子目录
     * @param maxBytes 本次允许的单文件上限（字节）
     * @return 存储信息
     */
    public StoredFile store(MultipartFile file, String dir, long maxBytes) {
        return store(file, dir, maxBytes, false);
    }

    /**
     * 保存图片到指定子目录：在通用校验之外追加图片扩展名与 MIME 双白名单（巡查截图/佐证图片等）。
     *
     * @param file 上传文件
     * @param dir  子目录
     * @return 存储信息
     */
    public StoredFile storeImage(MultipartFile file, String dir) {
        return store(file, dir, maxBytes, true);
    }

    /**
     * 统一入库前校验与写入：空文件、大小、文件名清洗、类型白名单只在这里维护一份。
     *
     * @param file      上传文件
     * @param dir       子目录
     * @param maxBytes  本次允许的单文件上限（字节）
     * @param imageOnly 是否只允许图片
     * @return 存储信息
     */
    private StoredFile store(MultipartFile file, String dir, long maxBytes, boolean imageOnly) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        // 白名单与高危 MIME 校验必须在写入存储之前，避免危险文件先落盘再被拒绝
        if (imageOnly) {
            AttachmentSecurityPolicy.validateImageUpload(originalName, file.getContentType());
        } else {
            AttachmentSecurityPolicy.validateUpload(originalName, file.getContentType());
        }
        String storedName = UUID.randomUUID().toString().replace("-", "") + suffixOf(originalName);
        String relativePath = dir + "/" + storedName;
        // 落库与写入对象存储的 contentType 都用安全映射值，避免客户端上报的脏 MIME
        String contentType = AttachmentSecurityPolicy.safeDownloadMediaType(originalName).toString();
        if (minioEnabled()) {
            uploadToMinio(file, relativePath, contentType);
        } else {
            copyToLocal(file, relativePath);
        }
        return new StoredFile(originalName, storedName, relativePath, file.getSize(), contentType);
    }

    /**
     * 打开文件输入流，由调用方负责关闭（下载响应由 Spring 写出后自动关闭）。
     *
     * @param relativePath 相对路径
     * @return 文件输入流
     */
    public InputStream openStream(String relativePath) {
        if (!StringUtils.hasText(relativePath)) {
            throw new ServiceException("附件文件不存在");
        }
        if (minioEnabled()) {
            return openMinioStream(relativePath);
        }
        Path target = localPath(relativePath);
        if (!Files.exists(target)) {
            throw new ServiceException("附件文件不存在");
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException ex) {
            log.error("附件读取失败：{}", relativePath, ex);
            throw new ServiceException("附件读取失败");
        }
    }

    /**
     * 删除文件，文件不存在时忽略。
     *
     * @param relativePath 相对路径
     */
    public void delete(String relativePath) {
        if (!StringUtils.hasText(relativePath)) {
            return;
        }
        if (minioEnabled()) {
            deleteFromMinio(relativePath);
            return;
        }
        try {
            Path root = localRoot();
            Path target = root.resolve(relativePath).normalize();
            if (target.startsWith(root)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ex) {
            log.warn("附件物理文件删除失败：{}", relativePath, ex);
        }
    }

    /**
     * 是否启用 MinIO 对象存储。
     *
     * @return true 表示走对象存储，否则走本地磁盘
     */
    private boolean minioEnabled() {
        return STORAGE_MINIO.equalsIgnoreCase(storageType == null ? "" : storageType.trim());
    }

    /**
     * 写入本地磁盘。
     *
     * @param file         上传文件
     * @param relativePath 相对路径
     */
    private void copyToLocal(MultipartFile file, String relativePath) {
        Path root = localRoot();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw new ServiceException("附件存储路径非法");
        }
        try {
            Files.createDirectories(target.getParent());
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            log.error("附件保存失败：dir={}", relativePath, ex);
            throw new ServiceException("附件保存失败");
        }
    }

    /**
     * 上传到 MinIO 对象存储。
     *
     * @param file         上传文件
     * @param objectKey    桶内对象名
     * @param contentType  安全内容类型
     */
    private void uploadToMinio(MultipartFile file, String objectKey, String contentType) {
        ensureBucket();
        try (InputStream inputStream = file.getInputStream()) {
            minioClient().putObject(PutObjectArgs.builder()
                    .bucket(bucketName())
                    .object(objectKey)
                    .stream(inputStream, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
        } catch (IOException ex) {
            log.error("附件读取失败：{}", objectKey, ex);
            throw new ServiceException("附件保存失败");
        } catch (Exception ex) {
            log.error("对象存储上传失败：objectKey={}", objectKey, ex);
            throw new ServiceException("附件保存失败，请稍后重试");
        }
    }

    /**
     * 从 MinIO 读取对象流。
     *
     * @param objectKey 桶内对象名
     * @return 对象输入流
     */
    private InputStream openMinioStream(String objectKey) {
        ensureBucket();
        try {
            return minioClient().getObject(GetObjectArgs.builder()
                    .bucket(bucketName())
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.error("对象存储读取失败：objectKey={}", objectKey, ex);
            throw new ServiceException("附件读取失败");
        }
    }

    /**
     * 删除 MinIO 对象，删除不存在对象不报错。
     *
     * @param objectKey 桶内对象名
     */
    private void deleteFromMinio(String objectKey) {
        try {
            minioClient().removeObject(RemoveObjectArgs.builder()
                    .bucket(bucketName())
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.warn("对象存储删除失败：objectKey={}", objectKey, ex);
        }
    }

    /**
     * 确认存储桶存在，首次上传或下载时自动创建。
     */
    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            String bucket = bucketName();
            try {
                MinioClient client = minioClient();
                if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                    client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("对象存储桶已创建：{}", bucket);
                }
                bucketReady = true;
            } catch (Exception ex) {
                log.error("对象存储桶初始化失败：bucket={}", bucket, ex);
                throw new ServiceException("对象存储不可用，请稍后重试");
            }
        }
    }

    /**
     * 获取 MinIO 客户端，配置缺失时给出明确业务提示。
     *
     * @return MinIO 客户端
     */
    private MinioClient minioClient() {
        if (!StringUtils.hasText(minioConfig.getEndpoint())) {
            throw new ServiceException("对象存储未配置服务地址，请检查 emergency.file.minio.endpoint");
        }
        return minioConfig.client();
    }

    /**
     * 存储桶名称。
     *
     * @return 桶名
     */
    private String bucketName() {
        String bucket = minioConfig.getBucket();
        if (!StringUtils.hasText(bucket)) {
            throw new ServiceException("对象存储未配置存储桶，请检查 emergency.file.minio.bucket");
        }
        return bucket.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 本地存储根目录。
     *
     * @return 绝对路径
     */
    private Path localRoot() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    /**
     * 解析本地文件路径，越界时抛出业务异常。
     *
     * @param relativePath 相对路径
     * @return 文件路径
     */
    private Path localPath(String relativePath) {
        Path root = localRoot();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw new ServiceException("附件存储路径非法");
        }
        return target;
    }

    /**
     * 清洗文件名：去掉路径、非法字符并限制长度。
     *
     * @param original 原始文件名
     * @return 清洗后的文件名
     */
    private String sanitizeName(String original) {
        String name = StringUtils.hasText(original)
                ? Paths.get(original).getFileName().toString() : "附件";
        name = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(name.length() - MAX_NAME_LENGTH);
        }
        return name;
    }

    /**
     * 取文件扩展名。
     *
     * @param name 文件名
     * @return 扩展名，含点号
     */
    private String suffixOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : "";
    }

    /**
     * 存储结果。
     *
     * @param originalName 原始文件名
     * @param storedName   存储文件名
     * @param relativePath 相对路径
     * @param size         文件大小
     * @param contentType  内容类型
     */
    public record StoredFile(String originalName, String storedName, String relativePath, long size,
                             String contentType) {
    }
}
