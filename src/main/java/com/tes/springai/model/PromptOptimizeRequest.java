package com.tes.springai.model;

import lombok.Data;

/**
 * 提示词优化请求模型
 */
@Data
public class PromptOptimizeRequest {

    /**
     * 用户提示词草稿
     */
    private String prompt;

    /**
     * 当前选定的智能体 ID（可选，存在时注入其角色上下文参与优化）
     */
    private String agentId;
}
