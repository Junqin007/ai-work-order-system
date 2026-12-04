package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.CharsetUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.KnowledgeDocument;
import com.example.exception.CustomException;
import com.example.mapper.KnowledgeDocumentMapper;
import com.example.mapper.KnowledgeSegmentMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class KnowledgeDocumentService {

    private static final String PARSE_PENDING = "待解析";
    private static final String PARSE_SUCCESS = "已解析";
    private static final String PARSE_FAILED = "解析失败";
    private static final String VECTOR_PENDING = "未向量化";

    @Value("${file.storage-path:../files}")
    private String storagePath;

    @Resource
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Resource
    private KnowledgeSegmentMapper knowledgeSegmentMapper;
    @Resource
    private PgVectorService pgVectorService;

    public void add(KnowledgeDocument knowledgeDocument) {
        if (ObjectUtil.isEmpty(knowledgeDocument.getParseStatus())) {
            knowledgeDocument.setParseStatus(PARSE_PENDING);
        }
        if (ObjectUtil.isEmpty(knowledgeDocument.getVectorStatus())) {
            knowledgeDocument.setVectorStatus(VECTOR_PENDING);
        }
        String now = DateUtil.now();
        knowledgeDocument.setCreateTime(now);
        knowledgeDocument.setUpdateTime(now);
        knowledgeDocumentMapper.insert(knowledgeDocument);
    }

    @Transactional
    public void updateById(KnowledgeDocument knowledgeDocument) {
        KnowledgeDocument dbDocument = knowledgeDocumentMapper.selectById(knowledgeDocument.getId());
        if (ObjectUtil.isNull(dbDocument)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文档不存在");
        }

        if (isFileChanged(dbDocument, knowledgeDocument)) {
            clearGeneratedData(knowledgeDocument.getId());
            knowledgeDocument.setParsedText(null);
            knowledgeDocument.setParseTime(null);
            knowledgeDocument.setParseStatus(PARSE_PENDING);
            knowledgeDocument.setVectorStatus(VECTOR_PENDING);
            deleteStoredFile(dbDocument.getStoredName());
        }

        knowledgeDocument.setUpdateTime(DateUtil.now());
        knowledgeDocumentMapper.updateById(knowledgeDocument);
    }

    @Transactional
    public void deleteById(Integer id) {
        KnowledgeDocument document = knowledgeDocumentMapper.selectById(id);
        clearGeneratedData(id);
        knowledgeDocumentMapper.deleteById(id);
        if (document != null) {
            deleteStoredFile(document.getStoredName());
        }
    }

    public void deleteBatch(List<Integer> ids) {
        for (Integer id : ids) {
            deleteById(id);
        }
    }

    public List<KnowledgeDocument> selectAll(KnowledgeDocument knowledgeDocument) {
        return knowledgeDocumentMapper.selectAll(knowledgeDocument);
    }

    public PageInfo<KnowledgeDocument> selectPage(KnowledgeDocument knowledgeDocument, Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize);
        List<KnowledgeDocument> list = knowledgeDocumentMapper.selectAll(knowledgeDocument);
        return PageInfo.of(list);
    }

    /**
     * 文档文本解析。
     *
     * 这里不能加 @Transactional：失败分支要调用 markParseFail() 把状态写成“解析失败”再抛异常，
     * 而 CustomException 是运行时异常，在事务里抛出会触发回滚，刚写进去的失败状态也会被回滚掉，
     * 页面上就看不到失败标记，用户只会觉得点了没反应。
     */
    public KnowledgeDocument parseById(Integer id) {
        KnowledgeDocument knowledgeDocument = knowledgeDocumentMapper.selectById(id);
        if (ObjectUtil.isNull(knowledgeDocument)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文档不存在");
        }
        if (StrUtil.isBlank(knowledgeDocument.getStoredName()) && StrUtil.isBlank(knowledgeDocument.getFileName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文档文件不存在");
        }

        try {
            String text = parseFile(knowledgeDocument);
            if (StrUtil.isBlank(text)) {
                throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文档没有解析到有效文本");
            }

            clearGeneratedData(id);
            knowledgeDocument.setParsedText(formatParsedText(text));
            knowledgeDocument.setParseStatus(PARSE_SUCCESS);
            knowledgeDocument.setParseTime(DateUtil.now());
            knowledgeDocument.setVectorStatus(VECTOR_PENDING);
            knowledgeDocument.setUpdateTime(DateUtil.now());
            knowledgeDocumentMapper.updateById(knowledgeDocument);
            return knowledgeDocument;
        } catch (CustomException e) {
            markParseFail(knowledgeDocument);
            throw e;
        } catch (Exception e) {
            markParseFail(knowledgeDocument);
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "文档解析失败：" + e.getMessage());
        }
    }

    private boolean isFileChanged(KnowledgeDocument dbDocument, KnowledgeDocument inputDocument) {
        return StrUtil.isNotBlank(inputDocument.getStoredName())
                && !StrUtil.equals(dbDocument.getStoredName(), inputDocument.getStoredName());
    }

    private void clearGeneratedData(Integer documentId) {
        pgVectorService.deleteByDocumentId(documentId);
        knowledgeSegmentMapper.deleteByDocumentId(documentId);
        knowledgeDocumentMapper.resetProcessById(documentId, DateUtil.now());
    }

    private String parseFile(KnowledgeDocument knowledgeDocument) throws Exception {
        String storedName = StrUtil.blankToDefault(knowledgeDocument.getStoredName(), knowledgeDocument.getFileName());
        File base = storageDirectory().toFile().getCanonicalFile();
        File file = new File(base, storedName).getCanonicalFile();
        if (!file.toPath().startsWith(base.toPath())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文件路径非法");
        }
        if (!file.exists()) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "本地文件不存在");
        }

        String fileType = StrUtil.blankToDefault(knowledgeDocument.getFileType(), "").toLowerCase();
        if ("txt".equals(fileType) || "md".equals(fileType)) {
            return FileUtil.readString(file, CharsetUtil.CHARSET_UTF_8);
        }
        if ("docx".equals(fileType)) {
            return parseDocx(file);
        }
        if ("pdf".equals(fileType)) {
            return parsePdf(file);
        }
        throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "仅支持 PDF、Word(docx)、TXT、Markdown 文件解析");
    }

    private String parseDocx(File file) throws Exception {
        try (FileInputStream inputStream = new FileInputStream(file);
             XWPFDocument document = new XWPFDocument(inputStream)) {
            return document.getParagraphs().stream()
                    .map(XWPFParagraph::getText)
                    .filter(StrUtil::isNotBlank)
                    .collect(Collectors.joining("\n\n"));
        }
    }

    private String parsePdf(File file) throws Exception {
        try (PDDocument document = Loader.loadPDF(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    private String formatParsedText(String text) {
        return text.replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private void markParseFail(KnowledgeDocument knowledgeDocument) {
        clearGeneratedData(knowledgeDocument.getId());
        knowledgeDocument.setParsedText(null);
        knowledgeDocument.setParseTime(null);
        knowledgeDocument.setVectorStatus(VECTOR_PENDING);
        knowledgeDocument.setParseStatus(PARSE_FAILED);
        knowledgeDocument.setUpdateTime(DateUtil.now());
        knowledgeDocumentMapper.updateById(knowledgeDocument);
    }

    private void deleteStoredFile(String storedName) {
        if (StrUtil.isBlank(storedName)) {
            return;
        }
        try {
            File base = storageDirectory().toFile().getCanonicalFile();
            File target = new File(base, storedName).getCanonicalFile();
            if (target.toPath().startsWith(base.toPath())) {
                Files.deleteIfExists(target.toPath());
            }
        } catch (IOException e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "文档文件删除失败");
        }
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
}
