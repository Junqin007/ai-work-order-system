package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.AiModelConfig;
import com.example.entity.CustomerChatMessage;
import com.example.entity.CustomerChatRequest;
import com.example.entity.CustomerChatResponse;
import com.example.entity.CustomerChatSession;
import com.example.entity.CustomerChatSource;
import com.example.entity.KnowledgeDocument;
import com.example.entity.KnowledgeSource;
import com.example.entity.PromptTemplate;
import com.example.entity.User;
import com.example.exception.CustomException;
import com.example.mapper.AiModelConfigMapper;
import com.example.mapper.CustomerChatMessageMapper;
import com.example.mapper.CustomerChatSessionMapper;
import com.example.mapper.CustomerChatSourceMapper;
import com.example.mapper.KnowledgeDocumentMapper;
import com.example.mapper.PromptTemplateMapper;
import com.example.utils.TokenUtils;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@Service
public class CustomerChatService {

    private static final int DEFAULT_TOP_K = 5;
    private static final double DEFAULT_SIMILARITY_THRESHOLD = 0.2;
    private static final int HISTORY_LIMIT = 8;
    private static final String NO_ANSWER_TEXT = "知识库中暂未找到足够相关的资料。";

    @Resource
    private AiModelConfigMapper aiModelConfigMapper;
    @Resource
    private PromptTemplateMapper promptTemplateMapper;
    @Resource
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Resource
    private CustomerChatSessionMapper customerChatSessionMapper;
    @Resource
    private CustomerChatMessageMapper customerChatMessageMapper;
    /** 流式调用最长等待时间，超过后判定为模型无响应。 */
    private static final long STREAM_TIMEOUT_SECONDS = 120L;
    /** 换行符，供流式过滤器按行判定使用。 */
    private static final char CHAR_NEWLINE = '\n';
    private static final String STR_NEWLINE = String.valueOf(CHAR_NEWLINE);

    @Resource
    private CustomerChatSourceMapper customerChatSourceMapper;
    @Resource
    private EmbeddingService embeddingService;
    @Resource
    private PgVectorService pgVectorService;
    @Resource
    private LangChain4jModelFactory langChain4jModelFactory;

    /**
     * 同步问答。这里不加 @Transactional：方法中间要同步等待大模型返回，
     * 若整段包在事务里，数据库连接会被占用到模型响应为止，并发下会耗尽连接池。
     * 会话、消息、来源都是单表单行写入，各自自动提交即可。
     */
    public CustomerChatResponse ask(CustomerChatRequest request) {
        // 同步问答在 Web 线程内执行，可以直接从请求上下文取当前用户。
        PreparedChat preparedChat = prepareChat(request, TokenUtils.getCurrentUser());

        String answer;
        // 没有召回资料时，不让大模型硬编。
        if (preparedChat.sources.isEmpty()) {
            answer = NO_ANSWER_TEXT;
        } else {
            // 有召回资料时，调用聊天模型生成客服回答。
            answer = callChatModel(preparedChat.chatModel, preparedChat.promptTemplate.getContent(),
                    preparedChat.question, preparedChat.historyList, preparedChat.sources);
        }

        return finishAnswer(preparedChat, answer);
    }

    /**
     * 流式问答。方法本身不加事务：大模型输出可能持续几十秒，
     * 全程占着数据库连接会在并发下耗尽连接池。
     * 落库动作集中在 prepareChat 和 finishAnswer 两段，各自短事务提交。
     *
     * currentUser 由 Controller 在 Web 线程内解析后传入。子线程没有请求上下文，
     * 不能再调用 TokenUtils.getCurrentUser()。
     */
    public CustomerChatResponse askStream(CustomerChatRequest request, User currentUser, Consumer<String> chunkConsumer) {
        PreparedChat preparedChat = prepareChat(request, currentUser);
        String answer;
        if (preparedChat.sources.isEmpty()) {
            answer = NO_ANSWER_TEXT;
            chunkConsumer.accept(answer);
        } else {
            answer = callChatModelStream(preparedChat.chatModel, preparedChat.promptTemplate.getContent(),
                    preparedChat.question, preparedChat.historyList, preparedChat.sources, chunkConsumer);
        }
        return finishAnswer(preparedChat, answer);
    }

    private CustomerChatResponse finishAnswer(PreparedChat preparedChat, String answer) {
        // 保存 AI 客服回答消息。
        CustomerChatMessage assistantMessage = createMessage(preparedChat.session.getId(), "ASSISTANT", answer, DateUtil.now());
        // 保存本次回答引用的知识片段来源。
        saveSources(preparedChat.session.getId(), assistantMessage.getId(), preparedChat.sources);
        // 更新会话时间。
        updateSessionTime(preparedChat.session.getId());

        CustomerChatResponse response = new CustomerChatResponse();
        response.setSessionId(preparedChat.session.getId());
        response.setUserMessageId(preparedChat.userMessage.getId());
        response.setAssistantMessageId(assistantMessage.getId());
        response.setAnswer(answer);
        response.setSources(preparedChat.sources);
        return response;
    }

    private PreparedChat prepareChat(CustomerChatRequest request, User currentUser) {
        if (request == null || StrUtil.isBlank(request.getQuestion())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请输入客户问题");
        }
        String question = request.getQuestion().trim();
        if (question.length() > 2000) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "客户问题不能超过2000字");
        }
        AiModelConfig chatModel = getModelConfig(request.getChatModelConfigId(), "聊天模型");
        AiModelConfig embeddingModel = getModelConfig(request.getEmbeddingModelConfigId(), "向量模型");
        PromptTemplate promptTemplate = promptTemplateMapper.selectEnabledByCode("CUSTOMER_SERVICE_RAG");
        if (promptTemplate == null || StrUtil.isBlank(promptTemplate.getContent())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先启用 RAG 客服问答模板");
        }
        Integer topK = ObjectUtil.defaultIfNull(request.getTopK(), DEFAULT_TOP_K);
        Double threshold = ObjectUtil.defaultIfNull(request.getSimilarityThreshold(), DEFAULT_SIMILARITY_THRESHOLD);
        if (topK < 1 || topK > 20 || threshold < 0 || threshold > 1) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "检索数量应为1到20，相似度应为0到1");
        }

        CustomerChatSession session = getOrCreateSession(request, currentUser);
        List<CustomerChatMessage> historyList = getHistory(session.getId());
        CustomerChatMessage userMessage = createMessage(session.getId(), "USER", question, DateUtil.now());
        List<Double> questionVector = embeddingService.embed(embeddingModel, question);
        List<KnowledgeSource> sources = pgVectorService.searchSimilar(questionVector, topK, threshold);
        fillDocumentTitle(sources);

        PreparedChat preparedChat = new PreparedChat();
        preparedChat.question = question;
        preparedChat.chatModel = chatModel;
        preparedChat.promptTemplate = promptTemplate;
        preparedChat.session = session;
        preparedChat.userMessage = userMessage;
        preparedChat.historyList = historyList;
        preparedChat.sources = sources;
        return preparedChat;
    }

    private CustomerChatSession getOrCreateSession(CustomerChatRequest request, User currentUser) {
        // 如果前端传了 sessionId，说明继续旧会话。
        if (request.getSessionId() != null) {
            CustomerChatSession session = customerChatSessionMapper.selectById(request.getSessionId());
            if (session == null) {
                throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "客服会话不存在");
            }
            // 普通客户只能续聊属于自己的会话。
            assertSessionAccess(session, currentUser);
            return session;
        }
        String now = DateUtil.now();
        CustomerChatSession session = new CustomerChatSession();
        if (currentUser != null) {
            // 保存当前用户 ID。
            session.setUserId(currentUser.getId());
            // 客户名称优先使用 name，没有 name 就使用 username。
            session.setCustomerName(StrUtil.blankToDefault(currentUser.getName(), currentUser.getUsername()));
        } else {
            session.setCustomerName("在线客户");
        }
        // 会话标题取首次问题前 30 个字符。
        session.setTitle(buildTitle(request.getQuestion()));
        session.setStatus("会话中");
        session.setCreateTime(now);
        session.setUpdateTime(now);
        customerChatSessionMapper.insert(session);
        return session;
    }

    private CustomerChatMessage createMessage(Integer sessionId, String role, String content, String createTime) {
        CustomerChatMessage message = new CustomerChatMessage();
        // 绑定会话 ID。
        message.setSessionId(sessionId);
        // USER 表示客户，ASSISTANT 表示 AI 客服。
        message.setRole(role);
        // 保存消息正文。
        message.setContent(content);
        // 保存创建时间。
        message.setCreateTime(createTime);
        customerChatMessageMapper.insert(message);
        return message;
    }

    private List<CustomerChatMessage> getHistory(Integer sessionId) {
        // 查询最近 8 条消息，SQL 按 id desc 查询。
        List<CustomerChatMessage> list = customerChatMessageMapper.selectRecentBySessionId(sessionId, HISTORY_LIMIT);
        // 反转后变成正常时间顺序。
        Collections.reverse(list);
        return list;
    }

    private void saveSources(Integer sessionId, Integer messageId, List<KnowledgeSource> sources) {
        String now = DateUtil.now();
        for (KnowledgeSource source : sources) {
            CustomerChatSource chatSource = new CustomerChatSource();
            // 保存会话 ID。
            chatSource.setSessionId(sessionId);
            // 保存 AI 回复消息 ID。
            // 保存 AI 回答消息 ID。
            chatSource.setMessageId(messageId);
            // 保存命中的知识片段 ID。
            chatSource.setSegmentId(source.getSegmentId());
            // 保存知识库 ID。
            chatSource.setKnowledgeBaseId(source.getKnowledgeBaseId());
            // 保存文档 ID。
            chatSource.setDocumentId(source.getDocumentId());
            // 保存文档标题。
            chatSource.setDocumentTitle(source.getDocumentTitle());
            // 保存命中的片段内容。
            // 保存命中的知识片段内容。
            chatSource.setContent(source.getContent());
            // 保存相似度。
            chatSource.setSimilarity(source.getSimilarity());
            chatSource.setCreateTime(now);
            customerChatSourceMapper.insert(chatSource);
        }
    }

    private void updateSessionTime(Integer sessionId) {
        CustomerChatSession session = new CustomerChatSession();
        session.setId(sessionId);
        session.setUpdateTime(DateUtil.now());
        customerChatSessionMapper.updateById(session);
    }

    private void fillDocumentTitle(List<KnowledgeSource> sources) {
        for (KnowledgeSource source : sources) {
            // 没有文档 ID 时跳过。
            if (source.getDocumentId() == null) {
                continue;
            }
            // 根据 documentId 查询知识文档。
            KnowledgeDocument document = knowledgeDocumentMapper.selectById(source.getDocumentId());
            if (document != null) {
                // 把文档标题放进来源对象，前端右侧来源列表会展示。
                source.setDocumentTitle(document.getTitle());
            }
        }
    }

    private AiModelConfig getModelConfig(Integer id, String modelType) {
        // 客户端不展示模型配置，未传 ID 时读取该类型第一条启用配置。
        if (id == null) {
            AiModelConfig defaultConfig = aiModelConfigMapper.selectFirstEnabledByType(modelType);
            if (defaultConfig == null) {
                throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先配置并启用" + modelType);
            }
            return validateModelConfig(defaultConfig, modelType);
        }
        // 根据 ID 查询 ai_model_config。
        AiModelConfig modelConfig = aiModelConfigMapper.selectById(id);
        return validateModelConfig(modelConfig, modelType);
    }

    private AiModelConfig validateModelConfig(AiModelConfig modelConfig, String modelType) {
        if (modelConfig == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, modelType + "配置不存在");
        }
        // 必须选择正确模型类型。
        if (!modelType.equals(modelConfig.getModelType())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择正确的" + modelType + "配置");
        }
        // 模型必须启用。
        if (!"是".equals(modelConfig.getEnabled())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, modelType + "配置未启用");
        }
        // 接口地址、API Key、模型名称必须完整。
        if (StrUtil.hasBlank(modelConfig.getBaseUrl(), modelConfig.getApiKey(), modelConfig.getModelName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, modelType + "配置不完整");
        }
        // 初始化占位 API Key 不能直接调用。
        if (modelConfig.getApiKey().contains("请替换")) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请先在模型配置中填写真实 API Key");
        }
        return modelConfig;
    }

    private void assertSessionAccess(CustomerChatSession session, User currentUser) {
        // USER 角色只能使用 user_id 等于当前用户 ID 的会话。
        if (currentUser != null && "USER".equals(currentUser.getRole())
                && !currentUser.getId().equals(session.getUserId())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
    }

    private String callChatModel(AiModelConfig chatModel, String template, String question, List<CustomerChatMessage> historyList, List<KnowledgeSource> sources) {
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildPrompt(template, question, historyList, sources);
        try {
            // LangChain4jModelFactory 按 ai_model_config 里的地址、Key 和模型名取得 AI Service。
            String answer = langChain4jModelFactory.getPromptAgent(chatModel)
                    .generate(systemPrompt, userPrompt);
            if (StrUtil.isBlank(answer)) {
                throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型没有返回回答内容");
            }
            return answer;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型调用异常：" + e.getMessage());
        }
    }

    private String callChatModelStream(AiModelConfig chatModel, String template, String question,
                                       List<CustomerChatMessage> historyList, List<KnowledgeSource> sources,
                                       Consumer<String> chunkConsumer) {
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildPrompt(template, question, historyList, sources);
        StringBuilder rawAnswerBuilder = new StringBuilder();
        // 边生成边过滤：正常内容立即下发，只有疑似违规的行才暂扣到行尾再判定。
        SafeStreamFilter safeFilter = new SafeStreamFilter(chunkConsumer);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        try {
            StreamingChatModel streamingChatModel = langChain4jModelFactory.getStreamingChatModel(chatModel);
            List<ChatMessage> messages = List.of(
                    SystemMessage.from(systemPrompt),
                    UserMessage.from(userPrompt)
            );
            streamingChatModel.chat(messages, new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                    // 模型每吐一个片段就立刻处理，不再攒够一句才发。
                    if (partialResponse != null && !partialResponse.isEmpty()) {
                        rawAnswerBuilder.append(partialResponse);
                        safeFilter.accept(partialResponse);
                    }
                }

                @Override
                public void onCompleteResponse(ChatResponse completeResponse) {
                    // 个别模型只在结束时给出完整文本，这里兜底补发。
                    if (rawAnswerBuilder.length() == 0 && completeResponse != null
                            && completeResponse.aiMessage() != null
                            && StrUtil.isNotBlank(completeResponse.aiMessage().text())) {
                        String answer = completeResponse.aiMessage().text();
                        rawAnswerBuilder.append(answer);
                        safeFilter.accept(answer);
                    }
                    // 冲掉最后一行没有换行符收尾的内容。
                    safeFilter.finish();
                    latch.countDown();
                }

                @Override
                public void onError(Throwable error) {
                    errorRef.set(error);
                    latch.countDown();
                }
            });
            // 加超时：模型既不返回也不报错时，线程不能无限期挂住。
            if (!latch.await(STREAM_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型响应超时，请稍后重试");
            }
            if (errorRef.get() != null) {
                throw errorRef.get();
            }
            String answer = safeFilter.length() > 0
                    ? safeFilter.text()
                    : sanitizeAnswer(rawAnswerBuilder.toString());
            if (StrUtil.isBlank(answer)) {
                answer = NO_ANSWER_TEXT;
                chunkConsumer.accept(answer);
            }
            return answer;
        } catch (CustomException e) {
            throw e;
        } catch (Throwable e) {
            throw new CustomException(ResultCodeEnum.SYSTEM_ERROR.code, "聊天模型流式调用异常：" + e.getMessage());
        }
    }

    private String buildSystemPrompt() {
        // 这段提示词要守住两条线。
        // 一是人称：AI 不能自己去做、自己去要，但必须如实转述资料里的流程。
        // 两者混在一起时，模型会发现能说的话全被禁掉，只好回退成「资料不足」，
        // 而知识库里恰恰大量是「需要核对哪些信息」「由谁处理」这类内容。
        // 二是职责：资料相不相关由相似度阈值判定，不交给模型再判一遍。
        // 阈值过滤后还剩内容，就说明系统认定它相关，模型必须基于它回答；
        // 一条都不剩时 sources 为空，由 ask() 直接返回固定话术，根本不会调用模型。
        return "你是一名企业智能客服，请严格依据给定企业资料和历史对话回答。"
                + "只总结资料中已有的规则、流程、条件和注意事项，不做任何额外发挥。"
                + "资料里写明的办理流程、需要核对的信息、由哪个岗位处理，都要如实转述给用户，这正是回答的主体内容。"
                + "区别在人称：可以客观说明“按规范，这类情况需要核对发票抬头、税号和开票金额，并由财务处理”，"
                + "但不能以第一人称向用户索要订单号、付款信息、联系方式、截图或更多资料，"
                + "也不能声称自己已经查询订单、核实状态、记录工单、创建工单、发起退款、联系人工或后续跟进。"
                + "给到你的企业资料已经由系统按相似度阈值筛选过，凡是出现在资料里的内容都视为与问题相关，必须基于它作答。"
                + "不要自行判断资料够不够相关，也不要输出“知识库中暂未找到足够相关的资料”这类话 —— "
                + "检索不到资料的情况由系统在调用你之前就处理掉了，不会走到这里。"
                + "如果资料只覆盖了问题的一部分，就把覆盖到的部分讲清楚，不要因为不完整而整段放弃。"
                + "不要在回答正文里引导用户提交工单，页面下方已有固定工单入口。"
                + "回答要简洁、准确，只说知识库能支持的内容。";
    }

    /**
     * 流式安全过滤器。
     *
     * 违规判定（isUnsafeLine）是按整行做的，所以整行读完才能下结论。
     * 但如果为此把每一行都攒到行尾再发，用户看到的就是一行一行地蹦，不是逐字流式。
     *
     * 这里的做法是：只要当前行还没出现任何违规触发词，就认为它安全，逐字立即下发；
     * 一旦出现触发词，就切换成暂扣模式，把该行剩余内容攒到行尾再统一判定。
     * 正常回答不含触发词，全程逐字直出；只有疑似违规的那一行会短暂停顿。
     */
    private static final class SafeStreamFilter {

        private final Consumer<String> chunkConsumer;
        // 当前行已累积、但还没最终判定的内容。
        private final StringBuilder currentLine = new StringBuilder();
        // 当前行里已经下发给前端的字符数。
        private int emittedInLine = 0;
        // 已下发的全部安全文本，流结束后作为落库答案。
        private final StringBuilder emitted = new StringBuilder();

        private SafeStreamFilter(Consumer<String> chunkConsumer) {
            this.chunkConsumer = chunkConsumer;
        }

        private void accept(String partial) {
            for (int i = 0; i < partial.length(); i++) {
                char ch = partial.charAt(i);
                currentLine.append(ch);
                if (ch == CHAR_NEWLINE) {
                    // 行结束：整行判定，决定剩余未发部分是发还是丢。
                    closeLine();
                } else {
                    // 行未结束：不含触发词时立即下发新增字符。
                    tryEmit();
                }
            }
        }

        /** 当前行还没出现触发词时，把尚未下发的部分立即推给前端。 */
        private void tryEmit() {
            if (emittedInLine >= currentLine.length()) {
                return;
            }
            if (mayBeUnsafe(currentLine.toString())) {
                // 疑似违规，暂扣，等行尾再判。
                return;
            }
            String delta = currentLine.substring(emittedInLine);
            emittedInLine = currentLine.length();
            emitted.append(delta);
            chunkConsumer.accept(delta);
        }

        /** 行结束时的处理：安全就补发剩余部分，违规就丢弃整行。 */
        private void closeLine() {
            String line = currentLine.toString();
            String body = line.endsWith(STR_NEWLINE) ? line.substring(0, line.length() - 1) : line;
            if (isUnsafeLine(body)) {
                // 整行违规，触发词以及它后面的内容一律不再下发。
                // 触发词之前的内容如果已经发出去了就保留：它本身不含违规内容，
                // 而且已经显示在页面上，撤回反而会让屏幕内容和落库答案对不上。
            } else {
                String delta = line.substring(emittedInLine);
                if (!delta.isEmpty()) {
                    emitted.append(delta);
                    chunkConsumer.accept(delta);
                }
            }
            currentLine.setLength(0);
            emittedInLine = 0;
        }

        /**
         * 流结束：最后一行往往没有换行符收尾，这里补一次判定。
         * 注意不要为了凑格式给它补换行符 —— 那个字符模型没有产出过，
         * 补上去会让前端显示的内容比落库答案多一个换行。
         */
        private void finish() {
            if (currentLine.length() > 0) {
                closeLine();
            }
        }

        private String text() {
            return emitted.toString().trim();
        }

        private int length() {
            return emitted.length();
        }
    }

    /** 违规触发词。命中任意一个就暂扣当前行，等整行读完再用 isUnsafeLine 精判。 */
    private static final String[] UNSAFE_HINTS = {
            "请您", "请提供", "方便提供", "麻烦提供", "可以提供", "需要您提供", "请补充", "请填写",
            "我会", "我将", "我帮您", "为您", "马上", "稍后",
            "提交人工工单", "工单入口", "点击页面下方"
    };

    /**
     * 判断当前行是否可能违规。
     * 除了整词命中，还要判断行尾是不是某个触发词的前缀 —— 触发词可能被模型拆在两个片段里，
     * 先扣住才不会把半句违规内容放出去。
     */
    private static boolean mayBeUnsafe(String line) {
        for (String hint : UNSAFE_HINTS) {
            if (line.contains(hint)) {
                return true;
            }
            int max = Math.min(hint.length() - 1, line.length());
            for (int len = max; len > 0; len--) {
                if (line.endsWith(hint.substring(0, len))) {
                    return true;
                }
            }
        }
        return false;
    }

    private String sanitizeAnswer(String answer) {
        if (StrUtil.isBlank(answer)) {
            return "";
        }
        String[] lines = answer.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        List<String> safeLines = new ArrayList<>();
        for (String line : lines) {
            if (!isUnsafeLine(line)) {
                safeLines.add(line);
            }
        }
        return String.join("\n", safeLines)
                .replace("建议补充客服知识文档或提交人工工单处理。", "")
                .replace("建议您点击页面下方的提交人工工单入口，以便我们为您跟进。", "")
                .replace("如需进一步处理，请提交人工工单。", "")
                .trim();
    }

    private static boolean isUnsafeLine(String line) {
        String value = StrUtil.blankToDefault(line, "").trim();
        if (StrUtil.isBlank(value)) {
            return false;
        }
        boolean asksForDetails = containsAny(value, "请您", "请提供", "方便提供", "麻烦提供", "可以提供", "需要您提供", "请补充", "请填写")
                && containsAny(value, "订单", "付款", "支付", "联系方式", "截图", "资料", "信息", "详细", "原因");
        boolean claimsAction = containsAny(value, "我会", "我将", "我帮您", "为您", "马上", "稍后")
                && containsAny(value, "查询", "核实", "记录", "创建工单", "发起退款", "跟进", "处理");
        boolean ticketPrompt = containsAny(value, "提交人工工单", "工单入口", "点击页面下方");
        return asksForDetails || claimsAction || ticketPrompt;
    }

    private static boolean containsAny(String value, String... patterns) {
        for (String pattern : patterns) {
            if (value.contains(pattern)) {
                return true;
            }
        }
        return false;
    }

    private String buildPrompt(String template, String question, List<CustomerChatMessage> historyList, List<KnowledgeSource> sources) {
        return template
                // 替换客户问题。
                .replace("{question}", question)
                // 替换 RAG 召回资料。
                .replace("{context}", buildContext(sources))
                // 替换历史对话。
                .replace("{history}", buildHistory(historyList));
    }

    private String buildContext(List<KnowledgeSource> sources) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < sources.size(); i++) {
            KnowledgeSource source = sources.get(i);
            builder.append("【资料").append(i + 1).append("，相似度")
                    .append(String.format("%.2f", source.getSimilarity())).append("】\n")
                    .append(source.getContent()).append("\n\n");
        }
        return builder.toString();
    }

    private String buildHistory(List<CustomerChatMessage> historyList) {
        List<String> rows = new ArrayList<>();
        for (CustomerChatMessage message : historyList) {
            // USER 显示为客户，ASSISTANT 显示为智能客服。
            String role = "USER".equals(message.getRole()) ? "客户" : "智能客服";
            rows.add(role + "：" + message.getContent());
        }
        return String.join("\n", rows);
    }

    private String buildTitle(String question) {
        String value = question.trim();
        if (value.length() <= 30) {
            return value;
        }
        return value.substring(0, 30);
    }

    private static class PreparedChat {
        private String question;
        private AiModelConfig chatModel;
        private PromptTemplate promptTemplate;
        private CustomerChatSession session;
        private CustomerChatMessage userMessage;
        private List<CustomerChatMessage> historyList;
        private List<KnowledgeSource> sources;
    }
}
