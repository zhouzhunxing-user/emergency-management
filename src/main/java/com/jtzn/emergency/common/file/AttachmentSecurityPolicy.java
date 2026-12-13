package com.jtzn.emergency.common.file;

import com.jtzn.emergency.exception.ServiceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 附件安全策略：上传扩展名白名单、高危客户端 MIME 拦截与下载安全响应头。
 * <p>
 * 三套附件（统一附件、预案附件、资源附件）共用同一口径，避免各写一份校验逻辑而漏改。
 * 下载一律按文件名扩展名映射安全 {@link MediaType}，不信任客户端上报的 contentType，
 * 既防止存储型 XSS（如 .html / .svg 被浏览器当页面执行），也避免非法 MIME 字符串导致解析异常。
 */
public final class AttachmentSecurityPolicy {

    /** 下载响应的防嗅探头，配合 attachment 下载头阻断浏览器按内容猜测类型 */
    public static final String NOSNIFF_HEADER = "X-Content-Type-Options";

    /** 允许上传的扩展名：文档、图片、音视频、压缩包与地理轨迹数据 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            // 文档
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "txt", "md", "rtf", "ofd", "wps",
            // 图片（严禁 svg：可内嵌脚本，构成存储型 XSS）
            "jpg", "jpeg", "png", "gif", "bmp", "webp",
            // 音视频（事件回溯、现场证据）
            "mp4", "mov", "webm", "avi", "mp3", "wav", "m4a", "ogg",
            // 压缩包与地理轨迹数据
            "zip", "rar", "7z", "json", "geojson", "kml", "gpx");

    /** 图片专用上传扩展名白名单：巡查照片等纯图片场景，比通用附件更严 */
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    /** 图片专用客户端 MIME 白名单：含 octet-stream，兼容部分客户端不识别图片类型的情况 */
    private static final Set<String> ALLOWED_IMAGE_MEDIA_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "application/octet-stream");

    /** 图片校验统一提示文案 */
    private static final String IMAGE_ONLY_MESSAGE = "仅支持 JPG、PNG、WEBP 图片";

    /** 高危客户端 MIME 黑名单：即使扩展名合法也不放行 */
    private static final List<String> BLOCKED_MEDIA_TYPES = List.of(
            "text/html",
            "application/xhtml+xml",
            "image/svg+xml",
            "application/javascript",
            "text/javascript",
            "application/x-javascript",
            "application/x-msdownload",
            "application/x-sh",
            "application/x-httpd-php",
            "application/java-archive");

    /** 扩展名到下载媒体类型的安全映射，未登记的一律降级为二进制流 */
    private static final Map<String, MediaType> SAFE_MEDIA_TYPES = safeMediaTypes();

    private AttachmentSecurityPolicy() {
    }

    /**
     * 上传校验：扩展名白名单 + 高危 MIME 拦截。
     * <p>
     * 不强制要求 contentType 非空：部分客户端上传 ofd/wps/kml/rar 时给空值或 octet-stream，
     * 只要扩展名合法且未命中危险 MIME 即放行。
     *
     * @param originalFilename 原始文件名
     * @param contentType      客户端上报的内容类型，可空
     */
    public static void validateUpload(String originalFilename, String contentType) {
        String extension = extensionOf(originalFilename);
        if (extension == null) {
            throw new ServiceException("不支持的文件类型，请上传常见文档、图片、音视频或压缩包");
        }
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ServiceException("不支持上传该格式文件：" + extension);
        }
        String mediaType = baseMediaType(contentType);
        if (mediaType != null) {
            for (String blocked : BLOCKED_MEDIA_TYPES) {
                if (mediaType.equals(blocked)) {
                    throw new ServiceException("文件内容类型不被允许");
                }
            }
        }
    }

    /**
     * 图片专用上传校验：扩展名白名单 + 客户端 MIME 白名单双重拦截。
     * <p>
     * 堵死「文件名 evil.html + 请求头伪造 image/png」与「文件名 a.png + 请求头 text/html」两类绕过：
     * 扩展名与 MIME 必须同时落在各自白名单内。contentType 为空时只按扩展名放行。
     *
     * @param originalFilename 原始文件名
     * @param contentType      客户端上报的内容类型，可空
     */
    public static void validateImageUpload(String originalFilename, String contentType) {
        String extension = extensionOf(originalFilename);
        if (extension == null || !ALLOWED_IMAGE_EXTENSIONS.contains(extension)) {
            throw new ServiceException(IMAGE_ONLY_MESSAGE);
        }
        String mediaType = baseMediaType(contentType);
        if (mediaType != null && !ALLOWED_IMAGE_MEDIA_TYPES.contains(mediaType)) {
            throw new ServiceException(IMAGE_ONLY_MESSAGE);
        }
    }

    /**
     * 下载媒体类型：按清洗后的文件名扩展名映射，未登记或异常后缀降级为 application/octet-stream。
     *
     * @param fileName 文件名
     * @return 安全媒体类型
     */
    public static MediaType safeDownloadMediaType(String fileName) {
        String extension = extensionOf(fileName);
        if (extension == null) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        return SAFE_MEDIA_TYPES.getOrDefault(extension, MediaType.APPLICATION_OCTET_STREAM);
    }

    /**
     * 统一写入下载响应头：attachment 文件名、防嗅探与安全 Content-Type。
     *
     * @param builder  响应构造器
     * @param fileName 文件名
     * @return 已补齐安全头的响应构造器
     */
    public static ResponseEntity.BodyBuilder applyDownloadHeaders(ResponseEntity.BodyBuilder builder,
                                                                 String fileName) {
        String name = StringUtils.hasText(fileName) ? fileName : "附件";
        String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return builder
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                .header(NOSNIFF_HEADER, "nosniff")
                .contentType(safeDownloadMediaType(name));
    }

    /**
     * 取小写扩展名（不含点号），无扩展名或仅以点号结尾时返回 null。
     *
     * @param fileName 文件名
     * @return 扩展名
     */
    private static String extensionOf(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return null;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return null;
        }
        return fileName.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 取基础 MIME 类型：去掉分号参数（如 ; charset=utf-8）并转小写。
     *
     * @param contentType 客户端上报的内容类型
     * @return 基础类型，空值返回 null
     */
    private static String baseMediaType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return null;
        }
        int semicolon = contentType.indexOf(';');
        String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
        base = base.trim().toLowerCase(Locale.ROOT);
        return base.isEmpty() ? null : base;
    }

    /**
     * 构建扩展名到安全媒体类型的映射。
     *
     * @return 只读映射
     */
    private static Map<String, MediaType> safeMediaTypes() {
        Map<String, MediaType> map = new LinkedHashMap<>();
        // 文档
        map.put("pdf", MediaType.APPLICATION_PDF);
        map.put("doc", MediaType.parseMediaType("application/msword"));
        map.put("docx", MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        map.put("xls", MediaType.parseMediaType("application/vnd.ms-excel"));
        map.put("xlsx", MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        map.put("ppt", MediaType.parseMediaType("application/vnd.ms-powerpoint"));
        map.put("pptx", MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"));
        map.put("csv", MediaType.TEXT_PLAIN);
        map.put("txt", MediaType.TEXT_PLAIN);
        map.put("md", MediaType.TEXT_PLAIN);
        map.put("rtf", MediaType.parseMediaType("application/rtf"));
        // ofd / wps 无注册媒体类型，按二进制流下载最安全
        // 图片
        map.put("jpg", MediaType.IMAGE_JPEG);
        map.put("jpeg", MediaType.IMAGE_JPEG);
        map.put("png", MediaType.IMAGE_PNG);
        map.put("gif", MediaType.IMAGE_GIF);
        map.put("bmp", MediaType.parseMediaType("image/bmp"));
        map.put("webp", MediaType.parseMediaType("image/webp"));
        // 音视频
        map.put("mp4", MediaType.parseMediaType("video/mp4"));
        map.put("mov", MediaType.parseMediaType("video/quicktime"));
        map.put("webm", MediaType.parseMediaType("video/webm"));
        map.put("avi", MediaType.parseMediaType("video/x-msvideo"));
        map.put("mp3", MediaType.parseMediaType("audio/mpeg"));
        map.put("wav", MediaType.parseMediaType("audio/wav"));
        map.put("m4a", MediaType.parseMediaType("audio/mp4"));
        map.put("ogg", MediaType.parseMediaType("audio/ogg"));
        // 压缩包与地理轨迹数据
        map.put("zip", MediaType.parseMediaType("application/zip"));
        map.put("rar", MediaType.parseMediaType("application/vnd.rar"));
        map.put("7z", MediaType.parseMediaType("application/x-7z-compressed"));
        map.put("json", MediaType.APPLICATION_JSON);
        map.put("geojson", MediaType.parseMediaType("application/geo+json"));
        map.put("kml", MediaType.parseMediaType("application/vnd.google-earth.kml+xml"));
        map.put("gpx", MediaType.parseMediaType("application/gpx+xml"));
        return Map.copyOf(map);
    }
}
