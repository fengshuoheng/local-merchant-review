package com.hmdp.service;

import com.hmdp.dto.Result;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 点评总结服务。
 */
public interface AiSummaryService {

    /**
     * 同步生成商户点评总结，命中缓存时直接返回缓存内容。
     */
    Result summarize(Long shopId);

    /**
     * 以 SSE 流式返回商户点评总结。
     *
     * 事件约定：message 为增量文本，done 为完整结果，error 为降级提示。
     */
    SseEmitter stream(Long shopId);
}
