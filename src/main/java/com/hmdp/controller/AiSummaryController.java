package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.AiSummaryService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.annotation.Resource;

/**
 * AI 点评总结接口。
 */
@RestController
@RequestMapping("/ai")
public class AiSummaryController {

    @Resource
    private AiSummaryService aiSummaryService;

    /**
     * 同步生成商户点评总结。
     */
    @GetMapping("/summary")
    public Result summarize(@RequestParam("shopId") Long shopId) {
        return aiSummaryService.summarize(shopId);
    }

    /**
     * 流式生成商户点评总结。
     *
     * message 事件携带增量文本，done 事件携带完整结果，error 事件携带降级提示。
     */
    @GetMapping(value = "/summary/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam("shopId") Long shopId) {
        return aiSummaryService.stream(shopId);
    }
}
