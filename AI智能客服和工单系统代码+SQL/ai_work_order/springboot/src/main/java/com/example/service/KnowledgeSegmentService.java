package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.AiModelConfig;
import com.example.entity.KnowledgeBase;
import com.example.entity.KnowledgeDocument;
import com.example.entity.KnowledgeSegment;
import com.example.entity.VectorizeRequest;
import com.example.exception.CustomException;
import com.example.mapper.AiModelConfigMapper;
import com.example.mapper.KnowledgeBaseMapper;
import com.example.mapper.KnowledgeDocumentMapper;
import com.example.mapper.KnowledgeSegmentMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class KnowledgeSegmentService {

    private static final int DEFAULT_CHUNK_SIZE = 500;
    private static final int DEFAULT_OVERLAP_SIZE = 80;
    private static final String PARSE_SUCCESS = "已解析";
    private static final String VECTOR_PENDING = "未向量化";
    private static final String VECTOR_SUCCESS = "已向量化";
    private static final String VECTOR_FAILED = "向量化失败";
    private static final String SENTENCE_ENDINGS = "。！？；.!?;";

    @Resource
    private KnowledgeSegmentMapper knowledgeSegmentMapper;
    @Resource
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Resource
    private KnowledgeBaseMapper knowledgeBaseMapper;
    @Resource
    private AiModelConfigMapper aiModelConfigMapper;
    @Resource
    private EmbeddingService embeddingService;
    @Resource
    private PgVectorService pgVectorService;

    @Transactional
    public List<KnowledgeSegment> generateByDocumentId(Integer documentId) {
        KnowledgeDocument document = knowledgeDocumentMapper.selectById(documentId);
        if (ObjectUtil.isNull(document)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "文档不存在");
        }
        if (!PARSE_SUCCESS.equals(document.getParseStatus()) || StrUtil.isBlank(document.getParsedText())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先完成文档解析");
        }

        KnowledgeBase knowledgeBase = knowledgeBaseMapper.selectById(document.getKnowledgeBaseId());
        int chunkSize = valueOrDefault(knowledgeBase == null ? null : knowledgeBase.getChunkSize(), DEFAULT_CHUNK_SIZE);
        int overlapSize = valueOrDefault(knowledgeBase == null ? null : knowledgeBase.getOverlapSize(), DEFAULT_OVERLAP_SIZE);
        validateChunkConfig(chunkSize, overlapSize);

        List<String> chunkList = splitText(document.getParsedText(), chunkSize, overlapSize);
        if (chunkList.isEmpty()) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "没有可生成片段的文本内容");
        }

        pgVectorService.deleteByDocumentId(documentId);
        knowledgeSegmentMapper.deleteByDocumentId(documentId);
        knowledgeDocumentMapper.updateVectorStatus(documentId, VECTOR_PENDING, DateUtil.now());

        String now = DateUtil.now();
        List<KnowledgeSegment> segmentList = new ArrayList<>();
        for (int i = 0; i < chunkList.size(); i++) {
            String content = chunkList.get(i);
            KnowledgeSegment segment = new KnowledgeSegment();
            segment.setKnowledgeBaseId(document.getKnowledgeBaseId());
            segment.setDocumentId(document.getId());
            segment.setSegmentIndex(i + 1);
            segment.setContent(content);
            segment.setCharCount(content.length());
            segment.setVectorStatus(VECTOR_PENDING);
            segment.setCreateTime(now);
            segment.setUpdateTime(now);
            knowledgeSegmentMapper.insert(segment);
            segmentList.add(segment);
        }
        return segmentList;
    }

    @Transactional
    public void deleteById(Integer id) {
        KnowledgeSegment segment = knowledgeSegmentMapper.selectById(id);
        if (ObjectUtil.isNull(segment)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "知识片段不存在");
        }
        pgVectorService.deleteBySegmentId(id);
        knowledgeSegmentMapper.deleteById(id);
        refreshDocumentVectorStatus(segment.getDocumentId());
    }

    public void deleteBatch(List<Integer> ids) {
        for (Integer id : ids) {
            deleteById(id);
        }
    }

    /**
     * 单条片段向量化。
     *
     * 这里不能加 @Transactional，有两个原因：
     * 一是方法中间要调用远程向量模型，把整段包进事务会让数据库连接一直占着，等模型返回才释放；
     * 二是失败分支需要把片段状态写成“向量化失败”再抛异常，而 CustomException 是运行时异常，
     * 在事务里抛出会触发回滚，刚写的失败状态也会被一起回滚，页面上永远看不到失败标记。
     */
    public void vectorizeById(Integer id, Integer modelConfigId) {
        if (ObjectUtil.isNull(modelConfigId)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型配置");
        }
        KnowledgeSegment segment = knowledgeSegmentMapper.selectById(id);
        if (ObjectUtil.isNull(segment)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "知识片段不存在");
        }
        AiModelConfig modelConfig = aiModelConfigMapper.selectById(modelConfigId);

        pgVectorService.deleteBySegmentId(id);
        try {
            List<Double> embedding = embeddingService.embed(modelConfig, segment.getContent());
            pgVectorService.saveSegmentVector(segment, embedding);
            knowledgeSegmentMapper.updateVectorStatus(id, VECTOR_SUCCESS, DateUtil.now());
            refreshDocumentVectorStatus(segment.getDocumentId());
        } catch (CustomException e) {
            knowledgeSegmentMapper.updateVectorStatus(id, VECTOR_FAILED, DateUtil.now());
            refreshDocumentVectorStatus(segment.getDocumentId());
            throw e;
        } catch (Exception e) {
            knowledgeSegmentMapper.updateVectorStatus(id, VECTOR_FAILED, DateUtil.now());
            refreshDocumentVectorStatus(segment.getDocumentId());
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "知识片段向量化失败：" + e.getMessage());
        }
    }

    public int vectorizeAll(VectorizeRequest request) {
        if (request == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量化条件");
        }
        if (ObjectUtil.isNull(request.getModelConfigId())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型配置");
        }

        KnowledgeSegment condition = new KnowledgeSegment();
        condition.setContent(request.getContent());
        condition.setKnowledgeBaseId(request.getKnowledgeBaseId());
        condition.setDocumentId(request.getDocumentId());
        condition.setVectorStatus(request.getVectorStatus());
        List<KnowledgeSegment> segmentList = knowledgeSegmentMapper.selectAll(condition);
        if (segmentList.isEmpty()) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "没有符合条件的知识片段");
        }
        for (KnowledgeSegment segment : segmentList) {
            vectorizeById(segment.getId(), request.getModelConfigId());
        }
        return segmentList.size();
    }

    public PageInfo<KnowledgeSegment> selectPage(KnowledgeSegment knowledgeSegment, Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize);
        List<KnowledgeSegment> list = knowledgeSegmentMapper.selectAll(knowledgeSegment);
        return PageInfo.of(list);
    }

    private List<String> splitText(String text, int chunkSize, int overlapSize) {
        String normalizedText = text.replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        String[] paragraphs = normalizedText.split("\\n\\s*\\n");
        List<String> chunkList = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String paragraph : paragraphs) {
            String value = paragraph.trim();
            if (StrUtil.isBlank(value)) {
                continue;
            }
            if (value.length() > chunkSize) {
                flushChunk(chunkList, current);
                splitLongParagraph(chunkList, value, chunkSize, overlapSize);
                continue;
            }
            if (current.length() > 0 && current.length() + value.length() + 2 > chunkSize) {
                flushChunk(chunkList, current);
            }
            if (current.length() > 0) {
                current.append("\n\n");
            }
            current.append(value);
        }
        flushChunk(chunkList, current);
        return chunkList;
    }

    private void splitLongParagraph(List<String> chunkList, String paragraph, int chunkSize, int overlapSize) {
        int start = 0;
        while (start < paragraph.length()) {
            int maxEnd = Math.min(start + chunkSize, paragraph.length());
            int end = findSentenceBoundary(paragraph, start, maxEnd, chunkSize);
            String chunk = paragraph.substring(start, end).trim();
            if (StrUtil.isNotBlank(chunk)) {
                chunkList.add(chunk);
            }
            if (end >= paragraph.length()) {
                break;
            }
            start = Math.max(end - overlapSize, start + 1);
        }
    }

    private int findSentenceBoundary(String paragraph, int start, int maxEnd, int chunkSize) {
        if (maxEnd >= paragraph.length()) {
            return paragraph.length();
        }
        int minEnd = start + Math.max(chunkSize / 2, 1);
        for (int i = maxEnd - 1; i >= minEnd && i > start; i--) {
            if (SENTENCE_ENDINGS.indexOf(paragraph.charAt(i)) >= 0) {
                return i + 1;
            }
        }
        return maxEnd;
    }

    private void flushChunk(List<String> chunkList, StringBuilder current) {
        if (current.length() == 0) {
            return;
        }
        String chunk = current.toString().trim();
        if (StrUtil.isNotBlank(chunk)) {
            chunkList.add(chunk);
        }
        current.setLength(0);
    }

    private int valueOrDefault(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }

    private void refreshDocumentVectorStatus(Integer documentId) {
        int total = knowledgeSegmentMapper.countByDocumentId(documentId);
        int success = knowledgeSegmentMapper.countByDocumentIdAndStatus(documentId, VECTOR_SUCCESS);
        int failed = knowledgeSegmentMapper.countByDocumentIdAndStatus(documentId, VECTOR_FAILED);
        String status = total > 0 && success == total ? VECTOR_SUCCESS : failed > 0 ? VECTOR_FAILED : VECTOR_PENDING;
        knowledgeDocumentMapper.updateVectorStatus(documentId, status, DateUtil.now());
    }

    private void validateChunkConfig(int chunkSize, int overlapSize) {
        if (chunkSize <= 0) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "切片长度必须大于0");
        }
        if (overlapSize < 0) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "重叠长度不能小于0");
        }
        if (overlapSize >= chunkSize) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "重叠长度必须小于切片长度");
        }
    }
}
