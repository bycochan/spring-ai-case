package com.tes.springai.service;

import com.tes.springai.model.Agent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 对话输入提示词优化服务
 * 调用大模型将用户口语化的提示词草稿优化为清晰、结构化、可执行的提示词
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PromptOptimizeService {

    /** 匹配 markdown 代码围栏（可带语言标记），用于提取围栏内的纯文本 */
    private static final Pattern CODE_FENCE_PATTERN = Pattern.compile("```(?:\\w+)?\\s*([\\s\\S]*?)```");

    private final ChatModel chatModel;
    private final AgentService agentService;

    /**
     * 优化用户输入的提示词草稿
     *
     * @param prompt  用户草稿（口语化描述）
     * @param agentId 可选，当前选定的智能体 ID，存在时注入其角色上下文；无效或不存在时按通用优化处理
     * @return 优化后的提示词纯文本
     */
    public String optimize(String prompt, String agentId) {
        // 防御式校验：草稿空白直接拒绝，不发起模型调用
        if (prompt == null || prompt.trim().isEmpty()) {
            throw new IllegalArgumentException("优化内容不能为空");
        }
        String draft = prompt.trim();
        log.info("提示词优化请求 agentId: {}, 草稿长度: {}", agentId, draft.length());

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(buildSystemMessage(agentId)));
        messages.add(new UserMessage(buildUserMessage(draft)));

        String response;
        try {
            response = chatModel.call(new Prompt(messages)).getResult().getOutput().getText();
        } catch (Exception e) {
            log.error("提示词优化模型调用失败 agentId: {}", agentId, e);
            // 失败不做模板降级：IllegalStateException 经全局异常处理器返回 503 与中文文案，堆栈仅入日志
            throw new IllegalStateException("提示词优化失败：AI 服务暂时不可用，请稍后重试", e);
        }

        String optimized = cleanUp(response);
        if (optimized.isEmpty()) {
            log.warn("提示词优化结果为空 agentId: {}", agentId);
            throw new IllegalStateException("提示词优化失败：模型返回内容为空");
        }
        log.info("提示词优化完成 agentId: {}, 优化后长度: {}", agentId, optimized.length());
        return optimized;
    }

    /**
     * 构建系统消息：定位提示词优化专家，agentId 有效时注入智能体角色上下文
     */
    private String buildSystemMessage(String agentId) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一位提示词优化专家，擅长将用户口语化、随意表达的提示词草稿优化为清晰、结构化、可直接执行的提示词。");

        Agent agent = findAgent(agentId);
        if (agent != null) {
            sb.append("\n\n当前对话选定的智能体信息如下，优化结果需贴合该智能体的角色定位与能力范围：");
            if (agent.getName() != null && !agent.getName().isEmpty()) {
                sb.append("\n- 智能体名称：").append(agent.getName());
            }
            if (agent.getDescription() != null && !agent.getDescription().isEmpty()) {
                sb.append("\n- 智能体描述：").append(agent.getDescription());
            }
            if (agent.getSystemPrompt() != null && !agent.getSystemPrompt().isEmpty()) {
                sb.append("\n- 智能体系统提示词：").append(agent.getSystemPrompt());
            }
        } else {
            sb.append("\n\n未指定智能体角色时，按通用助手场景进行优化。");
        }
        return sb.toString();
    }

    /**
     * 按 ID 查找智能体；未传 ID 或查找失败时返回 null，降级为通用优化（不抛错）
     */
    private Agent findAgent(String agentId) {
        if (agentId == null || agentId.trim().isEmpty()) {
            return null;
        }
        try {
            return agentService.getAgentById(agentId.trim());
        } catch (Exception e) {
            log.warn("按 agentId 查找智能体失败，降级为通用优化: {}", agentId);
            return null;
        }
    }

    /**
     * 构建用户消息：携带草稿与优化要求，要求只返回纯文本
     */
    private String buildUserMessage(String draft) {
        StringBuilder sb = new StringBuilder();
        sb.append("请优化以下提示词草稿：\n");
        sb.append(draft).append("\n\n");
        sb.append("优化要求：\n");
        sb.append("1. 在保留用户原意的基础上，使表达清晰、结构化、可执行；\n");
        sb.append("2. 只返回优化后的提示词纯文本本身；\n");
        sb.append("3. 禁止返回 JSON，禁止使用 markdown 代码围栏（```），禁止添加任何解释性说明、前缀或后缀。");
        return sb.toString();
    }

    /**
     * 轻量清洗模型返回结果：去除 markdown 代码围栏与首尾空白
     */
    private String cleanUp(String response) {
        if (response == null || response.isEmpty()) {
            return "";
        }
        String text = response.trim();
        // 若模型仍返回了代码围栏，提取围栏内的文本
        if (text.contains("```")) {
            Matcher matcher = CODE_FENCE_PATTERN.matcher(text);
            if (matcher.find()) {
                text = matcher.group(1).trim();
            }
        }
        return text.trim();
    }
}
