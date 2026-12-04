package com.example.service;

import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.config.PgVectorConfig;
import com.example.entity.AiModelConfig;
import com.example.exception.CustomException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class EmbeddingService {

    @Resource
    private PgVectorConfig pgVectorConfig;
    @Resource
    private LangChain4jModelFactory langChain4jModelFactory;

    public List<Double> embed(AiModelConfig modelConfig, String text) {
        // 先校验向量模型配置是否可用。
        validateModelConfig(modelConfig);
        // 片段内容不能为空。
        if (StrUtil.isBlank(text)) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "知识片段内容不能为空");
        }

        try {
            // 工厂按 ai_model_config 构建 LangChain4j EmbeddingModel，维度来自 pgvector.dimension。
            float[] vector = langChain4jModelFactory
                    .getEmbeddingModel(modelConfig, pgVectorConfig.getDimension())
                    .embed(text).content().vector();
            List<Double> result = new ArrayList<>(vector.length);
            for (float value : vector) {
                // 转成 PGVectorService 使用的 List<Double>。
                result.add((double) value);
            }
            if (!result.isEmpty() && result.size() != pgVectorConfig.getDimension()) {
                throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code,
                        "向量维度不匹配，当前返回维度：" + result.size());
            }
            return result;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "向量模型调用异常：" + e.getMessage());
        }
    }

    private void validateModelConfig(AiModelConfig modelConfig) {
        // 没有模型配置时不能调用。
        if (modelConfig == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型配置");
        }
        // 必须选择模型类型为“向量模型”的配置。
        if (!"向量模型".equals(modelConfig.getModelType())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型类型的配置");
        }
        // 只有启用状态的模型可以使用。
        if (!"是".equals(modelConfig.getEnabled())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "当前向量模型配置未启用");
        }
        // 接口地址、API Key、模型名称都必须完整。
        if (StrUtil.hasBlank(modelConfig.getBaseUrl(), modelConfig.getApiKey(), modelConfig.getModelName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "向量模型配置不完整");
        }
        // 初始化 SQL 里的占位 API Key 不能直接使用。
        if (modelConfig.getApiKey().contains("请替换")) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先在模型配置中填写真实 API Key");
        }
    }

}
