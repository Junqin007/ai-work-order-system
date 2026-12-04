package com.example.controller;

import com.example.common.Result;
import com.example.common.enums.ResultCodeEnum;
import com.example.exception.CustomException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/files")
public class FileController {

    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    private static final Set<String> DOCUMENT_EXTENSIONS = Set.of("pdf", "docx", "txt", "md");
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Set<String> GENERAL_EXTENSIONS = Set.of("pdf", "docx", "txt", "md", "jpg", "jpeg", "png", "gif", "webp");

    @Value("${file.storage-path:../files}")
    private String storagePath;

    @Value("${fileBaseUrl:}")
    private String fileBaseUrl;

    @PostMapping("/upload")
    public Result upload(@RequestParam("file") MultipartFile file) {
        // 通用上传只允许文档与常见图片，单个文件不能超过 20MB
        Map<String, Object> result = store(file, GENERAL_EXTENSIONS);
        // 头像页面只需要下载地址，因此返回 url 字段
        return Result.success(result.get("url"));
    }

    @PostMapping("/uploadDocument")
    public Result uploadDocument(@RequestParam("file") MultipartFile file) {
        // 知识文档只允许进入解析器支持的四类文件，单个文件最大 20MB
        // store 完成空文件、大小、扩展名校验，并返回完整文件元数据
        return Result.success(store(file, DOCUMENT_EXTENSIONS));
    }

    @GetMapping("/download/{fileName:.+}")
    public void download(@PathVariable String fileName, HttpServletResponse response) throws IOException {
        // normalize 后再次校验目标仍在存储目录内，阻止路径穿越
        Path base = storageDirectory();
        Path target = base.resolve(fileName).normalize();
        // 规范化目标路径，并确保它仍位于存储目录内。
        if (!target.startsWith(base) || !Files.isRegularFile(target)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        // 设置 UTF-8 附件名、内容类型和内容长度，再输出文件。
        String encodedName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        String extension = extension(fileName);
        if (IMAGE_EXTENSIONS.contains(extension)) {
            response.setHeader("Content-Disposition", "inline; filename*=UTF-8''" + encodedName);
            response.setContentType(imageContentType(target, extension));
        } else {
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encodedName);
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        }
        response.setContentLengthLong(Files.size(target));
        Files.copy(target, response.getOutputStream());
    }

    private Map<String, Object> store(MultipartFile file, Set<String> allowedExtensions) {
        if (file == null || file.isEmpty()) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文件不能超过20MB");
        }
        String originalName = Paths.get(file.getOriginalFilename() == null ? "" : file.getOriginalFilename())
                .getFileName().toString();
        String extension = extension(originalName);
        if (!allowedExtensions.contains(extension)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "不支持的文件类型");
        }
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        try {
            Path base = storageDirectory();
            Files.createDirectories(base);
            Files.copy(file.getInputStream(), base.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "文件保存失败");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", fileBaseUrl + "/files/download/" + storedName);
        result.put("storedName", storedName);
        result.put("originalName", originalName);
        result.put("fileType", extension);
        result.put("fileSize", file.getSize());
        return result;
    }

    private Path storageDirectory() {
        Path configured = Paths.get(storagePath);
        if (configured.isAbsolute()) {
            return configured.normalize();
        }

        Path workDir = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path rootFiles = findRootFilesDirectory(workDir);
        if (rootFiles != null) {
            return rootFiles;
        }

        Path configuredFromWorkDir = workDir.resolve(configured).normalize();
        if (Files.exists(configuredFromWorkDir)) {
            return configuredFromWorkDir;
        }

        Path projectFiles = workDir.resolve("files").normalize();
        if (Files.exists(projectFiles)) {
            return projectFiles;
        }

        Path parentFiles = workDir.getParent() == null ? null : workDir.getParent().resolve("files").normalize();
        if (parentFiles != null && Files.exists(parentFiles)) {
            return parentFiles;
        }

        return configuredFromWorkDir;
    }

    private Path findRootFilesDirectory(Path workDir) {
        Path current = workDir;
        while (current != null) {
            Path files = current.resolve("files").normalize();
            if (Files.exists(files)) {
                return files;
            }

            Path appFiles = current.resolve("ai_work_order").resolve("files").normalize();
            if (Files.exists(appFiles)) {
                return appFiles;
            }
            current = current.getParent();
        }
        return null;
    }

    private String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String imageContentType(Path target, String extension) {
        try {
            String contentType = Files.probeContentType(target);
            if (contentType != null && !contentType.isBlank()) {
                return contentType;
            }
        } catch (IOException ignored) {
        }
        return switch (extension) {
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG_VALUE;
            case "png" -> MediaType.IMAGE_PNG_VALUE;
            case "gif" -> MediaType.IMAGE_GIF_VALUE;
            case "webp" -> "image/webp";
            default -> MediaType.APPLICATION_OCTET_STREAM_VALUE;
        };
    }
}
