package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.AiModelConfig;
import com.example.entity.CustomerChatMessage;
import com.example.entity.CustomerChatSession;
import com.example.entity.KnowledgeSource;
import com.example.entity.PromptTemplate;
import com.example.entity.ServiceTicket;
import com.example.entity.TicketCategory;
import com.example.entity.TicketReplyRequest;
import com.example.entity.User;
import com.example.exception.CustomException;
import com.example.mapper.AiModelConfigMapper;
import com.example.mapper.CustomerChatMessageMapper;
import com.example.mapper.CustomerChatSessionMapper;
import com.example.mapper.PromptTemplateMapper;
import com.example.mapper.ServiceTicketMapper;
import com.example.mapper.TicketCategoryMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import com.example.utils.TokenUtils;

@Service
public class ServiceTicketService {

    @Resource
    private ServiceTicketMapper serviceTicketMapper;
    @Resource
    private TicketCategoryMapper ticketCategoryMapper;
    @Resource
    private AiModelConfigMapper aiModelConfigMapper;
    @Resource
    private PromptTemplateMapper promptTemplateMapper;
    @Resource
    private CustomerChatMessageMapper customerChatMessageMapper;
    @Resource
    private CustomerChatSessionMapper customerChatSessionMapper;
    @Resource
    private EmbeddingService embeddingService;
    @Resource
    private PgVectorService pgVectorService;
    @Resource
    private LangChain4jModelFactory langChain4jModelFactory;

    public void add(ServiceTicket serviceTicket) {
        // 标题和内容不能为空，长度分别不能超过 200 和 5000。
        validateTicketContent(serviceTicket);
        // 没有工单编号时自动生成。
        if (StrUtil.isBlank(serviceTicket.getTicketNo())) {
            serviceTicket.setTicketNo(generateTicketNo());
        }
        // 没有优先级时默认中。
        if (StrUtil.isBlank(serviceTicket.getPriority())) {
            serviceTicket.setPriority("中");
        }
        // 没有状态时默认待处理。
        if (StrUtil.isBlank(serviceTicket.getStatus())) {
            serviceTicket.setStatus("待处理");
        }
        // 没有来源时默认人工创建。
        if (StrUtil.isBlank(serviceTicket.getSource())) {
            serviceTicket.setSource("人工创建");
        }
        String now = DateUtil.now();
        // 设置创建时间。
        serviceTicket.setCreateTime(now);
        // 设置更新时间。
        serviceTicket.setUpdateTime(now);
        // 如果状态是已解决，补解决时间。
        fillResolveTime(serviceTicket);
        serviceTicketMapper.insert(serviceTicket);
    }

    public void addByCustomer(ServiceTicket serviceTicket) {
        // 只接受当前登录的普通客户。
        // 查询条件中的 userId 同样由 JWT 当前用户覆盖。
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser == null || !"USER".equals(currentUser.getRole())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
        // 忽略请求中的身份和流程字段，全部由服务端赋值。
        serviceTicket.setId(null);
        serviceTicket.setUserId(currentUser.getId());
        serviceTicket.setCustomerName(StrUtil.blankToDefault(currentUser.getName(), currentUser.getUsername()));
        serviceTicket.setStatus("待处理");
        serviceTicket.setPriority("中");
        serviceTicket.setSource("客户提交");
        serviceTicket.setAssigneeId(null);
        add(serviceTicket);
    }

    public PageInfo<ServiceTicket> selectCustomerPage(ServiceTicket query, Integer pageNum, Integer pageSize) {
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser == null || !"USER".equals(currentUser.getRole())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
        query.setUserId(currentUser.getId());
        return selectPage(query, pageNum, pageSize);
    }

    public void deleteByCustomer(Integer id) {
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser == null || !"USER".equals(currentUser.getRole())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
        ServiceTicket ticket = serviceTicketMapper.selectById(id);
        if (ticket == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单不存在");
        }
        if (!currentUser.getId().equals(ticket.getUserId())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
        serviceTicketMapper.deleteById(id);
    }

    public void updateById(ServiceTicket serviceTicket) {
        // 每次编辑都更新 update_time。
        serviceTicket.setUpdateTime(DateUtil.now());
        fillResolveTime(serviceTicket);
        serviceTicketMapper.updateById(serviceTicket);
    }

    public void deleteById(Integer id) {
        // 根据 id 删除工单。
        serviceTicketMapper.deleteById(id);
    }

    public void deleteBatch(List<Integer> ids) {
        // 批量删除本质上是循环删除。
        for (Integer id : ids) {
            serviceTicketMapper.deleteById(id);
        }
    }

    public PageInfo<ServiceTicket> selectPage(ServiceTicket serviceTicket, Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize);
        // 查询工单列表。
        List<ServiceTicket> list = serviceTicketMapper.selectAll(serviceTicket);
        // 返回分页对象。
        return PageInfo.of(list);
    }

    public ServiceTicket classifyByAi(Integer id, Integer modelConfigId) {
        // 根据工单 ID 查询工单。
        ServiceTicket ticket = serviceTicketMapper.selectById(id);
        if (ticket == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单不存在");
        }
        // 获取页面指定的聊天模型，用于生成分类结果。
        // 校验并读取聊天模型配置。
        AiModelConfig chatModel = getChatModel(modelConfigId);
        // 按固定编码读取启用的工单分类模板。
        // 读取启用的 AI 工单分类 Prompt 模板。
        PromptTemplate template = promptTemplateMapper.selectEnabledByCode("TICKET_CLASSIFY");
        if (template == null || StrUtil.isBlank(template.getContent())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先启用 AI 工单分类模板");
        }

        // 查询启用状态的工单分类，提供给模型选择。
        List<TicketCategory> categoryList = ticketCategoryMapper.selectAll(enabledCategoryQuery());
        // 组装 Prompt 并调用聊天模型。
        String response = callChatModel(chatModel, buildPrompt(template.getContent(), ticket, categoryList),
                "你是客服工单分派助手，只返回 JSON，不要输出解释性文字。JSON 字段包含 category、priority、reason、suggestion。priority 只能是高、中、低。");
        // 解析模型返回的 JSON。
        JSONObject result = parseJsonResult(response);
        // 读取 AI 返回的分类名称。
        String category = result.getStr("category");
        // 归一化优先级，只保留高、中、低。
        String priority = normalizePriority(result.getStr("priority"));

        ServiceTicket updateTicket = new ServiceTicket();
        updateTicket.setId(ticket.getId());
        // 尝试把 AI 返回的分类名称匹配到系统分类。
        TicketCategory matchCategory = matchCategory(category, categoryList);
        if (matchCategory != null) {
            // 匹配成功时，回写系统分类 ID。
            updateTicket.setCategoryId(matchCategory.getId());
            // 保存匹配后的分类名称。
            updateTicket.setAiCategoryName(matchCategory.getName());
        } else {
            // 匹配失败时，只保存 AI 原始分类名称，不乱改 category_id。
            updateTicket.setAiCategoryName(category);
        }
        // 回写最终优先级。
        updateTicket.setPriority(priority);
        // 保存 AI 识别优先级。
        updateTicket.setAiPriority(priority);
        // 保存 AI 识别理由。
        updateTicket.setAiReason(result.getStr("reason"));
        // 保存 AI 处理建议。
        updateTicket.setAiSuggestion(result.getStr("suggestion"));
        // 保存识别时间。
        updateTicket.setAiClassifyTime(DateUtil.now());
        // 保存更新时间。
        updateTicket.setUpdateTime(DateUtil.now());
        serviceTicketMapper.updateById(updateTicket);
        // 返回更新后的工单。
        return serviceTicketMapper.selectById(id);
    }

    public ServiceTicket generateReplySuggestion(Integer id, TicketReplyRequest request) {
        // 根据工单 id 查询工单。
        ServiceTicket ticket = serviceTicketMapper.selectById(id);
        if (ticket == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单不存在");
        }
        // 请求体不能为空。
        if (request == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择模型配置");
        }
        // 获取聊天模型。
        // 校验聊天模型。
        AiModelConfig chatModel = getChatModel(request.getChatModelConfigId());
        // 获取向量模型。
        // 校验向量模型。
        AiModelConfig embeddingModel = getEmbeddingModel(request.getEmbeddingModelConfigId());
        // 获取 AI 回复建议模板。
        // 按固定编码读取启用的回复建议模板。
        // 读取启用的 AI 回复建议模板。
        PromptTemplate template = promptTemplateMapper.selectEnabledByCode("TICKET_REPLY_SUGGEST");
        if (template == null || StrUtil.isBlank(template.getContent())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先启用 AI 回复建议模板");
        }
        // 缺省检索参数为 5 条和 0.2，并在调用模型前校验范围。
        Integer topK = request.getTopK() == null ? 5 : request.getTopK();
        Double threshold = request.getSimilarityThreshold() == null ? 0.2 : request.getSimilarityThreshold();
        if (topK < 1 || topK > 20 || threshold < 0 || threshold > 1) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "检索数量应为1到20，相似度应为0到1");
        }

        // 用工单标题和内容组成检索问题。
        // 检索问题由工单标题和工单内容组成。
        String queryText = ticket.getTitle() + "\n" + ticket.getContent();
        // 把工单问题转成向量。
        // 使用向量模型生成 Embedding。
        List<Double> vector = embeddingService.embed(embeddingModel, queryText);
        // 获取召回数量和相似度阈值后检索相关知识片段。
        // 使用 PGVector 检索相关知识片段。
        List<KnowledgeSource> sources = pgVectorService.searchSimilar(vector, topK, threshold);
        // 把工单内容和知识上下文填入回复建议模板。
        // 把工单内容和知识片段填入模板。
        // 替换模板变量，拼接会话和工单处理结果。
        String prompt = template.getContent()
                .replace("{ticketContent}", buildTicketContent(ticket))
                .replace("{knowledgeContext}", buildKnowledgeContext(sources));
        // 调用聊天模型生成回复建议。
        String reply = callChatModel(chatModel, prompt, "你是资深客服主管，请生成一段清晰、礼貌、可直接发送给客户的回复建议。");

        ServiceTicket updateTicket = new ServiceTicket();
        updateTicket.setId(ticket.getId());
        // 保存 AI 回复建议。
        updateTicket.setAiReplySuggestion(reply);
        // 保存生成时间。
        updateTicket.setAiReplyTime(DateUtil.now());
        updateTicket.setUpdateTime(DateUtil.now());
        serviceTicketMapper.updateById(updateTicket);
        return serviceTicketMapper.selectById(id);
    }

    public void handle(ServiceTicket serviceTicket) {
        // 必须传工单 ID。
        if (serviceTicket == null || serviceTicket.getId() == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择工单");
        }
        // 确认工单存在。
        // 查询工单，确认存在。
        ServiceTicket ticket = serviceTicketMapper.selectById(serviceTicket.getId());
        if (ticket == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单不存在");
        }
        ServiceTicket updateTicket = new ServiceTicket();
        // 设置要更新的工单 ID。
        updateTicket.setId(serviceTicket.getId());
        // 保存处理结果。
        updateTicket.setHandleResult(serviceTicket.getHandleResult());
        // 保存最终客户回复。
        updateTicket.setCustomerReply(serviceTicket.getCustomerReply());
        // 保存工单状态。
        updateTicket.setStatus(serviceTicket.getStatus());
        // 保存处理时间。
        updateTicket.setHandleTime(DateUtil.now());
        updateTicket.setUpdateTime(DateUtil.now());
        // 状态为已解决时写入解决时间。
        // 如果状态是已解决，自动写解决时间。
        fillResolveTime(updateTicket);
        serviceTicketMapper.updateById(updateTicket);
    }

    public ServiceTicket qualityCheck(Integer id, Integer modelConfigId) {
        ServiceTicket ticket = serviceTicketMapper.selectById(id);
        if (ticket == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单不存在");
        }
        // 获取页面指定的聊天模型，用于生成质检结果。
        AiModelConfig chatModel = getChatModel(modelConfigId);
        // 按固定编码读取启用的服务质检模板。
        PromptTemplate template = promptTemplateMapper.selectEnabledByCode("SERVICE_QUALITY_CHECK");
        if (template == null || StrUtil.isBlank(template.getContent())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先启用 AI 服务质检模板");
        }

        String prompt = template.getContent()
                .replace("{conversation}", buildConversation(ticket.getSessionId()))
                .replace("{ticketResult}", buildQualityTicketResult(ticket));
        // 系统提示词里划定质检范围：只看工单本身的处理过程。
        // 没有会话记录是本系统的正常形态，不能当成缺陷、风险或扣分项
        String response = callChatModel(chatModel, prompt,
                "你是客服质检专员，只返回 JSON，不要输出解释性文字。JSON 字段包含 score、level、conclusion、risk、suggestion。"
                        + "score 为0到100整数，level 为优秀、良好、需改进之一。"
                        + "质检范围只限于工单本身的处理过程：处理是否及时、表达是否礼貌、问题是否解决、处理结果是否完整。"
                        + "本系统的工单与客服会话相互独立，没有会话记录属于正常情况，"
                        + "不要把它写成缺陷、风险或扣分理由，risk 字段也不要提及会话关联。");
        // 解析质检结果。
        JSONObject result = parseQualityResult(response);

        ServiceTicket updateTicket = new ServiceTicket();
        updateTicket.setId(ticket.getId());
        // 保存质检评分。
        updateTicket.setQualityScore(result.getInt("score"));
        // 保存质检等级。
        updateTicket.setQualityLevel(result.getStr("level"));
        // 保存质检结论。
        updateTicket.setQualityConclusion(result.getStr("conclusion"));
        // 保存风险点。
        updateTicket.setQualityRisk(result.getStr("risk"));
        // 保存改进建议。
        updateTicket.setQualitySuggestion(result.getStr("suggestion"));
        // 保存质检时间。
        updateTicket.setQualityCheckTime(DateUtil.now());
        updateTicket.setUpdateTime(DateUtil.now());
        serviceTicketMapper.updateById(updateTicket);
        return serviceTicketMapper.selectById(id);
    }

    public Map<String, Object> overview() {
        // 查询全部工单。
        List<ServiceTicket> tickets = serviceTicketMapper.selectAll(new ServiceTicket());
        // 查询全部客服会话。
        List<CustomerChatSession> sessions = customerChatSessionMapper.selectAll(new CustomerChatSession());
        Map<String, Object> result = new HashMap<>();
        // 工单总数。
        result.put("ticketTotal", tickets.size());
        // 待处理工单数。
        result.put("pendingCount", countTicketByStatus(tickets, "待处理"));
        // 处理中工单数。
        result.put("processingCount", countTicketByStatus(tickets, "处理中"));
        // 已解决工单数。
        result.put("resolvedCount", countTicketByStatus(tickets, "已解决"));
        // 已关闭工单数。
        result.put("closedCount", countTicketByStatus(tickets, "已关闭"));
        // 高优先级工单数。
        result.put("highPriorityCount", countTicketByPriority(tickets, "高"));
        // AI 分类次数。
        result.put("aiClassifiedCount", countAiClassified(tickets));
        // AI 回复次数。
        result.put("aiReplyCount", countAiReply(tickets));
        // 已质检工单数。
        result.put("qualityCheckedCount", countQualityChecked(tickets));
        // 平均质检分。
        result.put("averageQualityScore", averageQualityScore(tickets));
        // 会话总数。
        result.put("sessionTotal", sessions.size());
        // 已评价会话数。
        result.put("evaluatedSessionCount", countEvaluatedSession(sessions));
        // 平均满意度。
        result.put("averageSatisfactionScore", averageSatisfactionScore(sessions));
        return result;
    }

    private String generateTicketNo() {
        // WO + 年月日时分秒毫秒，生成工单编号。
        return "WO" + DateUtil.format(DateUtil.date(), "yyyyMMddHHmmssSSS");
    }

    private void fillResolveTime(ServiceTicket serviceTicket) {
        // 状态为已解决并且解决时间为空时，自动写入当前时间。
        if ("已解决".equals(serviceTicket.getStatus()) && StrUtil.isBlank(serviceTicket.getResolveTime())) {
            serviceTicket.setResolveTime(DateUtil.now());
        }
    }

    private AiModelConfig getChatModel(Integer modelConfigId) {
        // 必须选择聊天模型配置。
        if (modelConfigId == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择聊天模型配置");
        }
        // 根据 ID 查询模型配置。
        AiModelConfig modelConfig = aiModelConfigMapper.selectById(modelConfigId);
        if (modelConfig == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "聊天模型配置不存在");
        }
        // 分类功能只能使用聊天模型。
        if (!"聊天模型".equals(modelConfig.getModelType())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择聊天模型类型的配置");
        }
        if (!"是".equals(modelConfig.getEnabled())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "聊天模型配置未启用");
        }
        // baseUrl、apiKey、modelName 都不能为空。
        if (StrUtil.hasBlank(modelConfig.getBaseUrl(), modelConfig.getApiKey(), modelConfig.getModelName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "聊天模型配置不完整");
        }
        if (modelConfig.getApiKey().contains("请替换")) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先在模型配置中填写真实 API Key");
        }
        return modelConfig;
    }

    private AiModelConfig getEmbeddingModel(Integer modelConfigId) {
        if (modelConfigId == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型配置");
        }
        AiModelConfig modelConfig = aiModelConfigMapper.selectById(modelConfigId);
        if (modelConfig == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "向量模型配置不存在");
        }
        if (!"向量模型".equals(modelConfig.getModelType())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择向量模型类型的配置");
        }
        if (!"是".equals(modelConfig.getEnabled())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "向量模型配置未启用");
        }
        if (StrUtil.hasBlank(modelConfig.getBaseUrl(), modelConfig.getApiKey(), modelConfig.getModelName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "向量模型配置不完整");
        }
        if (modelConfig.getApiKey().contains("请替换")) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先在模型配置中填写真实 API Key");
        }
        return modelConfig;
    }

    private TicketCategory enabledCategoryQuery() {
        TicketCategory query = new TicketCategory();
        // 只把启用分类交给 AI 判断。
        query.setStatus("启用");
        return query;
    }

    private String buildPrompt(String template, ServiceTicket ticket, List<TicketCategory> categoryList) {
        // question 由工单标题和工单内容组成。
        String question = "工单标题：" + ticket.getTitle() + "\n工单内容：" + ticket.getContent();
        // conversation 是关联客服会话内容。
        String conversation = buildConversation(ticket.getSessionId());
        // categoryText 是系统可选分类列表。
        String categoryText = buildCategoryText(categoryList);
        return template
                // 替换模板中的问题变量。
                .replace("{question}", question)
                // 替换模板中的会话变量，同时追加可选分类列表。
                .replace("{conversation}", conversation + "\n\n可选工单分类：\n" + categoryText);
    }

    private String buildConversation(Integer sessionId) {
        // 本系统的工单和客服会话是两条独立的数据，工单不要求由会话转来，
        // 所以绝大多数工单都没有会话记录。这里把这件事说成常态，
        // 不能写成「未关联」，否则模型会把它当成流程缺陷写进质检结论
        if (sessionId == null) {
            return "本工单为独立提交，系统中工单与客服会话相互独立，无会话记录可供质检";
        }
        // 查询这个会话下的全部聊天消息。
        List<CustomerChatMessage> messageList = customerChatMessageMapper.selectBySessionId(sessionId);
        if (messageList.isEmpty()) {
            return "关联会话暂无消息";
        }
        StringBuilder builder = new StringBuilder();
        for (CustomerChatMessage message : messageList) {
            // USER 显示为客户，ASSISTANT 显示为 AI客服。
            String role = "USER".equals(message.getRole()) ? "客户" : "AI客服";
            builder.append(role).append("：").append(message.getContent()).append("\n");
        }
        return builder.toString();
    }

    private String buildCategoryText(List<TicketCategory> categoryList) {
        StringBuilder builder = new StringBuilder();
        for (TicketCategory category : categoryList) {
            // 把分类名称和分类说明一起给模型，让模型更容易选对。
            builder.append(category.getName()).append("：").append(category.getDescription()).append("\n");
        }
        return builder.toString();
    }

    private String callChatModel(AiModelConfig chatModel, String prompt, String systemPrompt) {
        try {
            // systemPrompt 约束 JSON 格式，prompt 放入工单内容和可选分类。
            String answer = langChain4jModelFactory.getPromptAgent(chatModel)
                    .generate(systemPrompt, prompt);
            if (StrUtil.isBlank(answer)) {
                throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型没有返回识别结果");
            }
            return answer;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型调用异常：" + e.getMessage());
        }
    }

    private void validateTicketContent(ServiceTicket ticket) {
        if (ticket == null || StrUtil.hasBlank(ticket.getTitle(), ticket.getContent())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单标题和问题描述不能为空");
        }
        if (ticket.getTitle().length() > 200 || ticket.getContent().length() > 5000) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "工单标题不能超过200字，问题描述不能超过5000字");
        }
    }

    private JSONObject parseJsonResult(String content) {
        // 去掉首尾空格。
        String json = content.trim();
        // 兼容模型额外输出说明文字的情况，截取第一个 { 到最后一个 }。
        // 兼容模型输出额外文字，截取第一个 { 到最后一个 }。
        int start = json.indexOf("{");
        int end = json.lastIndexOf("}");
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        // 解析 JSON。
        JSONObject result = JSONUtil.parseObj(json);
        // category 和 priority 是必需字段。
        if (StrUtil.hasBlank(result.getStr("category"), result.getStr("priority"))) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "AI 工单分类结果缺少分类或优先级");
        }
        return result;
    }

    private JSONObject parseQualityResult(String content) {
        // 先截取并解析 JSON 对象。
        JSONObject result = parseJsonObject(content);
        // score 是必填字段。
        Integer score = result.getInt("score");
        if (score == null) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "AI 质检结果缺少评分");
        }
        // 小于 0 时修正为 0。
        if (score < 0) {
            result.set("score", 0);
        }
        // 大于 100 时修正为 100。
        if (score > 100) {
            result.set("score", 100);
        }
        // 如果模型没有返回等级，就根据分数自动计算等级。
        if (StrUtil.isBlank(result.getStr("level"))) {
            result.set("level", levelByScore(result.getInt("score")));
        }
        return result;
    }

    private JSONObject parseJsonObject(String content) {
        String json = content.trim();
        int start = json.indexOf("{");
        int end = json.lastIndexOf("}");
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        return JSONUtil.parseObj(json);
    }

    private String normalizePriority(String priority) {
        // 如果模型返回的是标准值，直接使用。
        if ("高".equals(priority) || "中".equals(priority) || "低".equals(priority)) {
            return priority;
        }
        // 如果返回内容包含高，统一成高。
        if (priority != null && priority.contains("高")) {
            return "高";
        }
        // 如果返回内容包含低，统一成低。
        if (priority != null && priority.contains("低")) {
            return "低";
        }
        // 其他异常情况默认中。
        return "中";
    }

    private TicketCategory matchCategory(String categoryName, List<TicketCategory> categoryList) {
        // AI 没有返回分类名称时，匹配失败。
        if (StrUtil.isBlank(categoryName)) {
            return null;
        }
        for (TicketCategory category : categoryList) {
            // AI 返回内容包含系统分类名称，认为匹配成功。
            // 系统分类名称包含 AI 返回内容，也认为匹配成功。
            if (categoryName.contains(category.getName()) || category.getName().contains(categoryName)) {
                return category;
            }
        }
        return null;
    }

    private String buildTicketContent(ServiceTicket ticket) {
        StringBuilder builder = new StringBuilder();
        // 放入工单编号。
        builder.append("工单编号：").append(ticket.getTicketNo()).append("\n");
        // 放入客户名称。
        builder.append("客户名称：").append(ticket.getCustomerName()).append("\n");
        // 放入工单标题。
        builder.append("工单标题：").append(ticket.getTitle()).append("\n");
        // 放入工单内容。
        builder.append("工单内容：").append(ticket.getContent()).append("\n");
        // 优先使用人工分类名称，没有时使用 AI 分类名称。
        builder.append("工单分类：").append(StrUtil.blankToDefault(ticket.getCategoryName(), ticket.getAiCategoryName())).append("\n");
        // 放入优先级。
        builder.append("优先级：").append(ticket.getPriority()).append("\n");
        // 如果有 AI 分类理由，也一起给模型参考。
        if (StrUtil.isNotBlank(ticket.getAiReason())) {
            builder.append("AI识别理由：").append(ticket.getAiReason()).append("\n");
        }
        return builder.toString();
    }

    private String buildKnowledgeContext(List<KnowledgeSource> sources) {
        // 没有召回资料时，明确告诉模型没有相关片段。
        if (sources.isEmpty()) {
            return "知识库中未检索到相关片段";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < sources.size(); i++) {
            KnowledgeSource source = sources.get(i);
            // 每条资料包含序号、相似度和片段内容。
            builder.append("【资料").append(i + 1).append("，相似度")
                    .append(String.format("%.2f", source.getSimilarity())).append("】\n")
                    .append(source.getContent()).append("\n\n");
        }
        return builder.toString();
    }

    private String buildQualityTicketResult(ServiceTicket ticket) {
        StringBuilder builder = new StringBuilder();
        builder.append("工单编号：").append(ticket.getTicketNo()).append("\n");
        builder.append("客户名称：").append(ticket.getCustomerName()).append("\n");
        builder.append("工单标题：").append(ticket.getTitle()).append("\n");
        builder.append("工单内容：").append(ticket.getContent()).append("\n");
        // 工单状态。
        builder.append("工单状态：").append(ticket.getStatus()).append("\n");
        // AI 回复建议，没有则写无。
        builder.append("AI回复建议：").append(StrUtil.blankToDefault(ticket.getAiReplySuggestion(), "无")).append("\n");
        // 最终客户回复，没有则写无。
        builder.append("最终客户回复：").append(StrUtil.blankToDefault(ticket.getCustomerReply(), "无")).append("\n");
        // 处理结果，没有则写无。
        builder.append("处理结果：").append(StrUtil.blankToDefault(ticket.getHandleResult(), "无")).append("\n");
        return builder.toString();
    }

    private String levelByScore(Integer score) {
        // 90 分及以上为优秀。
        if (score >= 90) {
            return "优秀";
        }
        // 75 分及以上为良好。
        if (score >= 75) {
            return "良好";
        }
        // 75 分以下为需改进。
        return "需改进";
    }

    private int countTicketByStatus(List<ServiceTicket> tickets, String status) {
        int count = 0;
        for (ServiceTicket ticket : tickets) {
            if (status.equals(ticket.getStatus())) {
                count++;
            }
        }
        return count;
    }

    private int countTicketByPriority(List<ServiceTicket> tickets, String priority) {
        int count = 0;
        for (ServiceTicket ticket : tickets) {
            if (priority.equals(ticket.getPriority())) {
                count++;
            }
        }
        return count;
    }

    private int countAiClassified(List<ServiceTicket> tickets) {
        int count = 0;
        for (ServiceTicket ticket : tickets) {
            if (StrUtil.isNotBlank(ticket.getAiClassifyTime())) {
                count++;
            }
        }
        return count;
    }

    private int countAiReply(List<ServiceTicket> tickets) {
        int count = 0;
        for (ServiceTicket ticket : tickets) {
            if (StrUtil.isNotBlank(ticket.getAiReplyTime())) {
                count++;
            }
        }
        return count;
    }

    private int countQualityChecked(List<ServiceTicket> tickets) {
        int count = 0;
        for (ServiceTicket ticket : tickets) {
            if (ticket.getQualityScore() != null) {
                count++;
            }
        }
        return count;
    }

    private double averageQualityScore(List<ServiceTicket> tickets) {
        int count = 0;
        int total = 0;
        for (ServiceTicket ticket : tickets) {
            if (ticket.getQualityScore() != null) {
                count++;
                total += ticket.getQualityScore();
            }
        }
        return count == 0 ? 0 : Math.round(total * 100.0 / count) / 100.0;
    }

    private int countEvaluatedSession(List<CustomerChatSession> sessions) {
        int count = 0;
        for (CustomerChatSession session : sessions) {
            if (session.getSatisfactionScore() != null) {
                count++;
            }
        }
        return count;
    }

    private double averageSatisfactionScore(List<CustomerChatSession> sessions) {
        int count = 0;
        int total = 0;
        for (CustomerChatSession session : sessions) {
            if (session.getSatisfactionScore() != null) {
                count++;
                total += session.getSatisfactionScore();
            }
        }
        return count == 0 ? 0 : Math.round(total * 100.0 / count) / 100.0;
    }
}
