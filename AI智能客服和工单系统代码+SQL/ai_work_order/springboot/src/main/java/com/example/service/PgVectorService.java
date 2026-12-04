package com.example.service;

import cn.hutool.core.date.DateUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.config.PgVectorConfig;
import com.example.entity.KnowledgeSegment;
import com.example.entity.KnowledgeSource;
import com.example.exception.CustomException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class PgVectorService {

    @Resource
    private PgVectorConfig pgVectorConfig;

    public void saveSegmentVector(KnowledgeSegment segment, List<Double> embedding) {
        initTable();
        deleteBySegmentId(segment.getId());
        String sql = "insert into " + pgVectorConfig.getTableName() + " " +
                "(segment_id, knowledge_base_id, document_id, content, embedding, create_time, update_time) " +
                "values (?, ?, ?, ?, ?::vector, ?, ?)";
        String now = DateUtil.now();
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, segment.getId());
            statement.setInt(2, segment.getKnowledgeBaseId());
            statement.setInt(3, segment.getDocumentId());
            statement.setString(4, segment.getContent());
            statement.setString(5, toVectorLiteral(embedding));
            statement.setString(6, now);
            statement.setString(7, now);
            statement.executeUpdate();
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "写入 PGVector 失败：" + e.getMessage());
        }
    }

    public void deleteBySegmentId(Integer segmentId) {
        // 先确保向量表存在，否则第一次就执行删除会因为表不存在而失败。
        initTable();
        String sql = "delete from " + pgVectorConfig.getTableName() + " where segment_id = ?";
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, segmentId);
            statement.executeUpdate();
        } catch (Exception e) {
            // 不能吞掉异常：删除失败会在向量库里留下已删片段的向量，
            // 这些残留数据仍会被检索命中，客服回答会引用已经不存在的资料。
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "删除 PGVector 片段向量失败：" + e.getMessage());
        }
    }

    public void deleteByDocumentId(Integer documentId) {
        // 先确保向量表存在，否则第一次就执行删除会因为表不存在而失败。
        initTable();
        String sql = "delete from " + pgVectorConfig.getTableName() + " where document_id = ?";
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, documentId);
            statement.executeUpdate();
        } catch (Exception e) {
            // 同上，删除失败必须暴露出来，不能留下检索得到、实际已删除的向量。
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "删除 PGVector 文档向量失败：" + e.getMessage());
        }
    }

    public List<KnowledgeSource> searchSimilar(List<Double> embedding, Integer topK, Double similarityThreshold) {
        initTable();
        String sql = "select segment_id, knowledge_base_id, document_id, content, " +
                "(1 - (embedding <=> ?::vector)) as similarity " +
                "from " + pgVectorConfig.getTableName() + " " +
                "where (1 - (embedding <=> ?::vector)) >= ? " +
                "order by embedding <=> ?::vector " +
                "limit ?";
        List<KnowledgeSource> sourceList = new ArrayList<>();
        String vector = toVectorLiteral(embedding);
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, vector);
            statement.setString(2, vector);
            statement.setDouble(3, similarityThreshold);
            statement.setString(4, vector);
            statement.setInt(5, topK);
            ResultSet resultSet = statement.executeQuery();
            while (resultSet.next()) {
                KnowledgeSource source = new KnowledgeSource();
                source.setSegmentId(resultSet.getInt("segment_id"));
                source.setKnowledgeBaseId(resultSet.getInt("knowledge_base_id"));
                source.setDocumentId(resultSet.getInt("document_id"));
                source.setContent(resultSet.getString("content"));
                source.setSimilarity(resultSet.getDouble("similarity"));
                sourceList.add(source);
            }
            return sourceList;
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "PGVector 相似度检索失败：" + e.getMessage());
        }
    }

    public void initTable() {
        String sql = "create table if not exists " + pgVectorConfig.getTableName() + " (" +
                "id bigserial primary key, " +
                "segment_id int unique not null, " +
                "knowledge_base_id int, " +
                "document_id int, " +
                "content text, " +
                "embedding vector(" + pgVectorConfig.getDimension() + "), " +
                "create_time varchar(255), " +
                "update_time varchar(255)" +
                ")";
        String indexSql = "create index if not exists idx_" + pgVectorConfig.getTableName() + "_embedding " +
                "on " + pgVectorConfig.getTableName() + " using ivfflat (embedding vector_cosine_ops) with (lists = 100)";
        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("create extension if not exists vector");
            statement.execute(sql);
            statement.execute(indexSql);
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "初始化 PGVector 表失败：" + e.getMessage());
        }
    }

    private Connection getConnection() throws Exception {
        return DriverManager.getConnection(pgVectorConfig.getUrl(), pgVectorConfig.getUsername(), pgVectorConfig.getPassword());
    }

    private String toVectorLiteral(List<Double> embedding) {
        return "[" + embedding.stream().map(String::valueOf).collect(Collectors.joining(",")) + "]";
    }
}
