package com.tes.springai.service;

import com.tes.springai.model.Agent;
import io.milvus.client.MilvusServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * PromptOptimizeService 测试类：
 * 覆盖成功优化与清洗、智能体上下文注入、空白草稿校验、模型异常向上传播四类场景
 */
@SpringBootTest
class PromptOptimizeServiceTest {

    @Autowired
    private PromptOptimizeService promptOptimizeService;

    @MockBean
    private ChatModel chatModel;

    @MockBean
    private RAGService ragService;

    @MockBean
    private KnowledgeBaseService knowledgeBaseService;

    @MockBean
    private MilvusServiceClient milvusClient;

    @MockBean
    private MCPClientService mcpClientService;

    @MockBean
    private AgentService agentService;

    @BeforeEach
    void setUp() {
        // Mock 代码助手 Agent
        Agent codeAgent = Agent.builder()
                .id("code-assistant")
                .name("代码助手")
                .description("专注于编程和技术问题的 AI 助手")
                .systemPrompt("你是一个专业的编程助手。")
                .enableMCP(false)
                .build();
        when(agentService.getAgentById("code-assistant")).thenReturn(codeAgent);
        // Mock Agent 不存在的场景（供降级路径验证）
        when(agentService.getAgentById(eq("not-exist")))
                .thenThrow(new IllegalArgumentException("Agent 不存在: not-exist"));
    }

    /** 场景 1：成功优化，剥离模型返回的 markdown 代码围栏并返回纯文本 */
    @Test
    void testOptimizeSuccessCleansMarkdownFence() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(reply("```text\n请编写一个快速排序算法，输入为数组，输出为升序数组。\n```"));

        String optimized = promptOptimizeService.optimize("帮我写个排序", null);

        assertEquals("请编写一个快速排序算法，输入为数组，输出为升序数组。", optimized);
    }

    /** 场景 2：agentId 有效时，智能体名称/描述/系统提示词注入系统消息作为角色上下文 */
    @Test
    void testOptimizeInjectsAgentContextIntoSystemMessage() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("优化结果"));

        promptOptimizeService.optimize("帮我写个排序", "code-assistant");

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        String systemText = firstSystemText(captor.getValue());
        assertTrue(systemText.contains("提示词优化专家"), "系统消息应定位优化专家角色，实际为: " + systemText);
        assertTrue(systemText.contains("代码助手"), "系统消息应包含智能体名称，实际为: " + systemText);
        assertTrue(systemText.contains("专注于编程和技术问题的 AI 助手"), "系统消息应包含智能体描述，实际为: " + systemText);
        assertTrue(systemText.contains("你是一个专业的编程助手。"), "系统消息应包含智能体系统提示词，实际为: " + systemText);
    }

    /** 场景 2 补充：agentId 无效时降级为通用优化，不抛错且不注入无效智能体信息 */
    @Test
    void testOptimizeInvalidAgentIdFallsBackToGeneric() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("通用优化结果"));

        String optimized = promptOptimizeService.optimize("帮我写个排序", "not-exist");

        assertEquals("通用优化结果", optimized);
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        String systemText = firstSystemText(captor.getValue());
        assertFalse(systemText.contains("not-exist"), "无效 agentId 不应注入系统消息，实际为: " + systemText);
    }

    /** 场景 3：草稿为空白或 null 时抛出校验异常，且不发起任何模型调用 */
    @Test
    void testOptimizeBlankPromptThrowsWithoutModelCall() {
        assertThrows(IllegalArgumentException.class, () -> promptOptimizeService.optimize("   ", null));
        assertThrows(IllegalArgumentException.class, () -> promptOptimizeService.optimize(null, null));
        verify(chatModel, never()).call(any(Prompt.class));
    }

    /** 场景 4：模型调用异常向上传播为 IllegalStateException（经全局异常处理器返回 503），不做静默降级 */
    @Test
    void testOptimizeModelCallErrorPropagates() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("模型连接超时"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> promptOptimizeService.optimize("帮我写个排序", null));
        assertTrue(ex.getMessage().contains("提示词优化失败"), "异常应带中文错误信息，实际为: " + ex.getMessage());
    }

    /** 场景 4 补充：模型返回空内容（如仅返回空白围栏）视为失败，抛出异常而非返回空串 */
    @Test
    void testOptimizeEmptyModelResultThrows() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("```\n   \n```"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> promptOptimizeService.optimize("帮我写个排序", null));
        assertTrue(ex.getMessage().contains("内容为空"), "空结果应报中文错误，实际为: " + ex.getMessage());
    }

    /**
     * 构造模型同步回复
     */
    private org.springframework.ai.chat.model.ChatResponse reply(String text) {
        return new org.springframework.ai.chat.model.ChatResponse(
                List.of(new Generation(new AssistantMessage(text))));
    }

    /**
     * 取 Prompt 中第一条系统消息的文本
     */
    private String firstSystemText(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(SystemMessage.class::isInstance)
                .map(message -> ((SystemMessage) message).getText())
                .findFirst()
                .orElse("");
    }
}
