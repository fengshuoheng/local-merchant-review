package com.hmdp.client;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import javax.annotation.Resource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * DeepSeek Chat Completions 客户端（OpenAI 兼容协议）。
 *
 * 封装非流式与流式两种调用方式：流式通过 RestTemplate 的自定义 ResponseExtractor
 * 逐行读取 SSE 响应，避免把整个响应缓冲到内存后再解析。
 */
@Component
@Slf4j
public class DeepSeekClient {

    private static final String CHAT_PATH = "/chat/completions";

    @Resource
    private RestTemplate restTemplate;

    @Value("${ai.deepseek.api-key:}")
    private String apiKey;

    @Value("${ai.deepseek.base-url:https://api.deepseek.com}")
    private String baseUrl;

    @Value("${ai.deepseek.model:deepseek-chat}")
    private String model;

    @Value("${ai.deepseek.max-tokens:200}")
    private int maxTokens;

    public boolean isConfigured() {
        return StrUtil.isNotBlank(apiKey);
    }

    /**
     * 非流式调用，返回完整文本与 token 用量。
     */
    public ChatResult chat(String prompt) {
        long start = System.currentTimeMillis();
        HttpEntity<String> entity = new HttpEntity<>(buildBody(prompt, false).toString(), jsonHeaders());
        try {
            String resp = restTemplate.postForObject(chatUrl(), entity, String.class);
            if (StrUtil.isBlank(resp)) {
                throw new IllegalStateException("DeepSeek 返回空响应");
            }
            JSONObject respJson = JSONUtil.parseObj(resp);
            JSONArray choices = respJson.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new IllegalStateException("DeepSeek 响应缺少 choices");
            }
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            ChatResult result = new ChatResult();
            if (message != null) {
                result.setContent(message.getStr("content"));
            }
            fillUsage(respJson.getJSONObject("usage"), result);
            result.setElapsedMs(System.currentTimeMillis() - start);
            return result;
        } catch (HttpStatusCodeException e) {
            log.warn("DeepSeek 非流式调用失败，status={}, body={}",
                    e.getRawStatusCode(), abbreviate(e.getResponseBodyAsString()));
            throw e;
        }
    }

    /**
     * 流式调用。每收到一段增量文本就回调 {@code deltaHandler}，返回时汇总完整文本与用量。
     */
    public ChatResult stream(String prompt, DeltaHandler deltaHandler) {
        byte[] payload = buildBody(prompt, true).toString().getBytes(StandardCharsets.UTF_8);
        ChatResult result = new ChatResult();
        StringBuilder content = new StringBuilder();
        long start = System.currentTimeMillis();
        try {
            restTemplate.execute(chatUrl(), HttpMethod.POST, request -> {
                HttpHeaders headers = request.getHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setAccept(Collections.singletonList(MediaType.TEXT_EVENT_STREAM));
                headers.set("Authorization", "Bearer " + apiKey);
                // 指定长度可让 HttpURLConnection 走固定长度模式，避免分块传输
                headers.setContentLength(payload.length);
                request.getBody().write(payload);
            }, response -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.startsWith("data:")) {
                            continue;
                        }
                        String data = line.substring("data:".length()).trim();
                        if (data.isEmpty()) {
                            continue;
                        }
                        if ("[DONE]".equals(data)) {
                            break;
                        }
                        JSONObject chunk;
                        try {
                            chunk = JSONUtil.parseObj(data);
                        } catch (Exception parseError) {
                            log.debug("忽略无法解析的流式分片：{}", abbreviate(data));
                            continue;
                        }
                        fillUsage(chunk.getJSONObject("usage"), result);
                        JSONArray choices = chunk.getJSONArray("choices");
                        if (choices == null || choices.isEmpty()) {
                            continue;
                        }
                        JSONObject delta = choices.getJSONObject(0).getJSONObject("delta");
                        if (delta == null) {
                            continue;
                        }
                        String piece = delta.getStr("content");
                        if (StrUtil.isEmpty(piece)) {
                            continue;
                        }
                        if (content.length() == 0) {
                            result.setFirstTokenMs(System.currentTimeMillis() - start);
                        }
                        content.append(piece);
                        deltaHandler.onDelta(piece);
                    }
                }
                return null;
            });
        } catch (HttpStatusCodeException e) {
            log.warn("DeepSeek 流式调用失败，status={}, body={}",
                    e.getRawStatusCode(), abbreviate(e.getResponseBodyAsString()));
            throw e;
        }
        result.setContent(content.toString());
        result.setElapsedMs(System.currentTimeMillis() - start);
        return result;
    }

    private String chatUrl() {
        return StrUtil.removeSuffix(baseUrl, "/") + CHAT_PATH;
    }

    private JSONObject buildBody(String prompt, boolean stream) {
        JSONArray messages = JSONUtil.createArray();
        messages.add(JSONUtil.createObj().set("role", "user").set("content", prompt));

        JSONObject body = JSONUtil.createObj();
        body.set("model", model);
        body.set("messages", messages);
        body.set("max_tokens", maxTokens);
        body.set("temperature", 0.7);
        body.set("stream", stream);
        if (stream) {
            // 流式默认不返回用量，显式要求最后一个分片带上 usage
            body.set("stream_options", JSONUtil.createObj().set("include_usage", true));
        }
        return body;
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);
        return headers;
    }

    private void fillUsage(JSONObject usage, ChatResult result) {
        if (usage == null) {
            return;
        }
        Integer promptTokens = usage.getInt("prompt_tokens");
        Integer completionTokens = usage.getInt("completion_tokens");
        Integer totalTokens = usage.getInt("total_tokens");
        if (promptTokens != null) {
            result.setPromptTokens(promptTokens);
        }
        if (completionTokens != null) {
            result.setCompletionTokens(completionTokens);
        }
        if (totalTokens != null) {
            result.setTotalTokens(totalTokens);
        }
    }

    private String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= 300 ? text : text.substring(0, 300) + "...";
    }

    /**
     * 增量文本回调。允许抛出 IOException，由调用方处理前端连接中断。
     */
    @FunctionalInterface
    public interface DeltaHandler {
        void onDelta(String delta) throws IOException;
    }

    @Data
    public static class ChatResult {
        private String content;
        private Integer promptTokens;
        private Integer completionTokens;
        private Integer totalTokens;
        /** 首个增量分片到达耗时（毫秒），非流式调用为 null */
        private Long firstTokenMs;
        /** 本次调用总耗时（毫秒） */
        private Long elapsedMs;
    }
}
