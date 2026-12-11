package com.jtzn.emergency.common.file;

import com.jtzn.emergency.exception.ServiceException;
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
import java.util.UUID;

/**
 * 本地文件存储：统一处理上传目录、文件名清洗与路径越界校验。
 */
@Slf4j
@Service
public class FileStorageService {

    private static final int MAX_NAME_LENGTH = 120;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    @Value("${emergency.file.max-bytes:10485760}")
    private long maxBytes;

    /**
     * 保存文件到指定子目录。
     *
     * @param file 上传文件
     * @param dir  子目录，如 EVAL_EVIDENCE
     * @return 存储信息
     */
    public StoredFile store(MultipartFile file, String dir) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        // 白名单与高危 MIME 校验必须在落盘之前，避免危险文件先写入磁盘再被拒绝
        AttachmentSecurityPolicy.validateUpload(originalName, file.getContentType());
        String suffix = suffixOf(originalName);
        String storedName = UUID.randomUUID().toString().replace("-", "") + suffix;
        String relativePath = dir + "/" + storedName;
        Path root = root();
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
            log.error("附件保存失败：dir={}", dir, ex);
            throw new ServiceException("附件保存失败");
        }
        // 落库的 contentType 用安全映射值，避免客户端上报的脏 MIME 写进数据库
        return new StoredFile(originalName, storedName, relativePath, file.getSize(),
                AttachmentSecurityPolicy.safeDownloadMediaType(originalName).toString());
    }

    /**
     * 读取文件路径，越界或不存在时抛出业务异常。
     *
     * @param relativePath 相对路径
     * @return 文件路径
     */
    public Path load(String relativePath) {
        if (!StringUtils.hasText(relativePath)) {
            throw new ServiceException("附件文件不存在");
        }
        Path root = root();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root) || !Files.exists(target)) {
            throw new ServiceException("附件文件不存在");
        }
        return target;
    }

    /**
     * 删除物理文件，文件不存在时忽略。
     *
     * @param relativePath 相对路径
     */
    public void delete(String relativePath) {
        if (!StringUtils.hasText(relativePath)) {
            return;
        }
        try {
            Path root = root();
            Path target = root.resolve(relativePath).normalize();
            if (target.startsWith(root)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ex) {
            log.warn("附件物理文件删除失败：{}", relativePath, ex);
        }
    }

    /**
     * 上传根目录。
     *
     * @return 绝对路径
     */
    public Path root() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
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
