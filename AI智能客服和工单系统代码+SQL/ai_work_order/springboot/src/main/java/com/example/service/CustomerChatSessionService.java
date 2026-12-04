package com.example.service;

import cn.hutool.core.date.DateUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.CustomerChatMessage;
import com.example.entity.CustomerChatSession;
import com.example.entity.CustomerChatSource;
import com.example.entity.User;
import com.example.exception.CustomException;
import com.example.mapper.CustomerChatMessageMapper;
import com.example.mapper.CustomerChatSessionMapper;
import com.example.mapper.CustomerChatSourceMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.utils.TokenUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CustomerChatSessionService {

    @Resource
    private CustomerChatSessionMapper customerChatSessionMapper;
    @Resource
    private CustomerChatMessageMapper customerChatMessageMapper;
    @Resource
    private CustomerChatSourceMapper customerChatSourceMapper;

    public PageInfo<CustomerChatSession> selectPage(CustomerChatSession customerChatSession, Integer pageNum, Integer pageSize) {
        // 普通客户的查询条件由服务端强制限定为当前用户 ID。
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser != null && "USER".equals(currentUser.getRole())) {
            customerChatSession.setUserId(currentUser.getId());
        }
        // PageHelper 会拦截下一条查询 SQL，并自动拼接 limit 分页。
        PageHelper.startPage(pageNum, pageSize);
        // 根据客户名称、标题、状态、满意度查询会话列表。
        List<CustomerChatSession> list = customerChatSessionMapper.selectAll(customerChatSession);
        // 把 list 包装成 PageInfo，里面包含 list、total、pages 等分页信息。
        return PageInfo.of(list);
    }

    public Map<String, Object> detail(Integer id) {
        // 先查询会话基础信息。
        CustomerChatSession session = customerChatSessionMapper.selectById(id);
        if (session == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "客服会话不存在");
        }
        // 普通客户查看详情前必须通过会话归属校验。
        assertAccess(session);
        // 查询当前会话下的所有消息，按 id 升序排列。
        List<CustomerChatMessage> messages = customerChatMessageMapper.selectBySessionId(id);
        // 查询当前会话下的所有引用来源。
        List<CustomerChatSource> sources = customerChatSourceMapper.selectBySessionId(id);
        Map<String, Object> result = new HashMap<>();
        // 返回会话对象。
        result.put("session", session);
        // 返回消息列表。
        result.put("messages", messages);
        // 返回引用来源列表。
        result.put("sources", sources);
        return result;
    }

    public void evaluate(CustomerChatSession customerChatSession) {
        // 必须传入会话 ID，否则不知道评价哪一条会话。
        if (customerChatSession == null || customerChatSession.getId() == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择客服会话");
        }
        // 查询数据库中的会话，确认会话真实存在。
        CustomerChatSession dbSession = customerChatSessionMapper.selectById(customerChatSession.getId());
        if (dbSession == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "客服会话不存在");
        }
        // 普通客户只能评价属于自己的会话。
        assertAccess(dbSession);
        // 评分必须是 1 到 5。
        Integer score = customerChatSession.getSatisfactionScore();
        if (score == null || score < 1 || score > 5) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "满意度评分必须在1到5之间");
        }
        CustomerChatSession updateSession = new CustomerChatSession();
        // 设置要更新的会话 ID。
        updateSession.setId(customerChatSession.getId());
        // 更新满意度评分。
        updateSession.setSatisfactionScore(score);
        // 更新评价标签。
        updateSession.setSatisfactionTag(customerChatSession.getSatisfactionTag());
        // 更新评价内容。
        updateSession.setSatisfactionComment(customerChatSession.getSatisfactionComment());
        // 设置评价时间。
        updateSession.setEvaluateTime(DateUtil.now());
        // 提交评价后，会话状态变为已评价。
        updateSession.setStatus("已评价");
        // 更新会话更新时间。
        updateSession.setUpdateTime(DateUtil.now());
        customerChatSessionMapper.updateById(updateSession);
    }

    @Transactional
    public void deleteById(Integer id) {
        CustomerChatSession session = customerChatSessionMapper.selectById(id);
        if (session == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "客服会话不存在");
        }
        assertAccess(session);
        customerChatSourceMapper.deleteBySessionId(id);
        customerChatMessageMapper.deleteBySessionId(id);
        customerChatSessionMapper.deleteById(id);
    }

    private void assertAccess(CustomerChatSession session) {
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser != null && "USER".equals(currentUser.getRole())
                && !currentUser.getId().equals(session.getUserId())) {
            throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
        }
    }
}
