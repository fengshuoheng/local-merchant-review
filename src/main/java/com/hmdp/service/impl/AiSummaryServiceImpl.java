package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmdp.client.DeepSeekClient;
import com.hmdp.dto.Result;
import com.hmdp.entity.Blog;
import com.hmdp.service.AiSummaryService;
import com.hmdp.service.IBlogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.annotation.Resource;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * AI 点评总结。以商户下的探店笔记为素材调用 DeepSeek 生成点评，
 * 结果在 Redis 缓存 30 分钟；流式接口在独立线程池中执行，并受全局信号量限流。
 */
@Service
@Slf4j
public class AiSummaryServiceImpl implements AiSummaryService {

    private static final String AI_SUMMARY_KEY = "cache:aiSummary:";

    private static final String NO_BLOG_TEXT = "该商户暂无探店笔记，无法生成点评。";
    private static final String NO_KEY_TEXT = "未配置 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY 后重试。";
    private static final String BUSY_TEXT = "当前 AI 请求过多，请稍后再试。";
    private static final String FALLBACK_TEXT = "AI 服务暂时不可用，请稍后再试。";
    private static final String TIMEOUT_TEXT = "AI 生成超时，请稍后再试。";

    @Resource
    private IBlogService blogService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private DeepSeekClient deepSeekClient;

    @Resource
    private ThreadPoolExecutor aiStreamExecutor;

    @Resource
    private Semaphore aiRequestSemaphore;

    @Value("${ai.summary.cache-ttl-minutes:30}")
    private long cacheTtlMinutes;

    @Value("${ai.summary.max-blogs:20}")
    private int maxBlogs;

    @Value("${ai.summary.sse-timeout-ms:120000}")
    private long sseTimeoutMs;

    @Override
    public Result summarize(Long shopId) {
        String cacheKey = AI_SUMMARY_KEY + shopId;
        String cached = readCache(cacheKey);
        if (StrUtil.isNotBlank(cached)) {
            return Result.ok(cached);
        }
        if (!deepSeekClient.isConfigured()) {
            return Result.fail(NO_KEY_TEXT);
        }
        String material = loadMaterial(shopId);
        if (material == null) {
            return Result.fail(NO_BLOG_TEXT);
        }
        if (!aiRequestSemaphore.tryAcquire()) {
            return Result.fail(BUSY_TEXT);
        }

        long start = System.currentTimeMillis();
        try {
            DeepSeekClient.ChatResult result = deepSeekClient.chat(buildPrompt(material));
            String summary = result.getContent();
            if (StrUtil.isBlank(summary)) {
                return Result.fail(FALLBACK_TEXT);
            }
            writeCache(cacheKey, summary);
            log.info("AI 总结生成完成，shopId={}, promptTokens={}, completionTokens={}, totalTokens={}, elapsedMs={}",
                    shopId, result.getPromptTokens(), result.getCompletionTokens(),
                    result.getTotalTokens(), result.getElapsedMs());
            return Result.ok(summary);
        } catch (Exception e) {
            log.error("AI 总结生成失败，shopId={}, elapsedMs={}",
                    shopId, System.currentTimeMillis() - start, e);
            return Result.fail(isTimeout(e) ? TIMEOUT_TEXT : FALLBACK_TEXT);
        } finally {
            aiRequestSemaphore.release();
        }
    }

    @Override
    public SseEmitter stream(Long shopId) {
        SseEmitter emitter = new SseEmitter(sseTimeoutMs);
        String cacheKey = AI_SUMMARY_KEY + shopId;

        String cached = readCache(cacheKey);
        if (StrUtil.isNotBlank(cached)) {
            sendDone(emitter, cached, true, null);
            return emitter;
        }
        if (!deepSeekClient.isConfigured()) {
            sendError(emitter, NO_KEY_TEXT);
            return emitter;
        }
        if (!aiRequestSemaphore.tryAcquire()) {
            sendError(emitter, BUSY_TEXT);
            return emitter;
        }

        try {
            aiStreamExecutor.execute(() -> streamInWorker(shopId, emitter));
        } catch (RejectedExecutionException e) {
            aiRequestSemaphore.release();
            log.warn("AI 流式任务队列已满，shopId={}", shopId);
            sendError(emitter, BUSY_TEXT);
        }
        return emitter;
    }

    private void streamInWorker(Long shopId, SseEmitter emitter) {
        long start = System.currentTimeMillis();
        String cacheKey = AI_SUMMARY_KEY + shopId;
        try {
            String material = loadMaterial(shopId);
            if (material == null) {
                sendError(emitter, NO_BLOG_TEXT);
                return;
            }

            StringBuilder streamed = new StringBuilder();
            DeepSeekClient.ChatResult result = deepSeekClient.stream(buildPrompt(material), delta -> {
                streamed.append(delta);
                sendOrAbort(emitter, "message", JSONUtil.createObj().set("content", delta));
            });

            String summary = StrUtil.isNotBlank(result.getContent())
                    ? result.getContent()
                    : streamed.toString();
            if (StrUtil.isBlank(summary)) {
                sendError(emitter, FALLBACK_TEXT);
                return;
            }

            writeCache(cacheKey, summary);
            sendDone(emitter, summary, false, result);
            log.info("AI 流式总结完成，shopId={}, promptTokens={}, completionTokens={}, totalTokens={}, "
                            + "firstTokenMs={}, elapsedMs={}",
                    shopId, result.getPromptTokens(), result.getCompletionTokens(),
                    result.getTotalTokens(), result.getFirstTokenMs(), result.getElapsedMs());
        } catch (SseClientAbortException e) {
            log.info("客户端已断开，终止 AI 流式生成，shopId={}, elapsedMs={}",
                    shopId, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("AI 流式生成失败，shopId={}, elapsedMs={}",
                    shopId, System.currentTimeMillis() - start, e);
            sendError(emitter, isTimeout(e) ? TIMEOUT_TEXT : FALLBACK_TEXT);
        } finally {
            aiRequestSemaphore.release();
            emitter.complete();
        }
    }

    private String loadMaterial(Long shopId) {
        List<Blog> blogs = blogService.query()
                .eq("shop_id", shopId)
                .orderByDesc("liked")
                .last("limit " + maxBlogs)
                .list();
        if (blogs == null || blogs.isEmpty()) {
            return null;
        }
        return blogs.stream()
                .map(b -> (b.getTitle() != null ? b.getTitle() + "：" : "")
                        + (b.getContent() != null ? b.getContent() : ""))
                .collect(Collectors.joining("\n"));
    }

    private String buildPrompt(String material) {
        return "你是一名资深美食点评编辑。下面是同一家商户的多条用户探店笔记，请归纳成一段客观、精炼的中文点评。\n"
                + "要求：\n"
                + "1. 不超过 100 字，只输出点评正文，不要标题、编号或 Markdown；\n"
                + "2. 尽量覆盖口味、环境、服务、性价比，可点出推荐菜和需要注意的地方；\n"
                + "3. 只依据给出的笔记，不要编造未出现的信息。\n\n"
                + "探店笔记：\n" + material;
    }

    private String readCache(String cacheKey) {
        try {
            return stringRedisTemplate.opsForValue().get(cacheKey);
        } catch (Exception e) {
            log.warn("读取 AI 总结缓存失败，key={}", cacheKey, e);
            return null;
        }
    }

    private void writeCache(String cacheKey, String summary) {
        try {
            stringRedisTemplate.opsForValue().set(cacheKey, summary, cacheTtlMinutes, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn("写入 AI 总结缓存失败，key={}", cacheKey, e);
        }
    }

    private void sendDone(SseEmitter emitter, String summary, boolean cached,
                          DeepSeekClient.ChatResult result) {
        JSONObject payload = JSONUtil.createObj()
                .set("content", summary)
                .set("cached", cached);
        if (result != null) {
            payload.set("usage", usageJson(result));
            payload.set("firstTokenMs", result.getFirstTokenMs());
            payload.set("elapsedMs", result.getElapsedMs());
        }
        trySend(emitter, "done", payload);
        emitter.complete();
    }

    private void sendError(SseEmitter emitter, String message) {
        trySend(emitter, "error", JSONUtil.createObj().set("message", message));
        emitter.complete();
    }

    /**
     * 发送事件；客户端已断开时抛出运行时异常，以便终止后续的模型读取。
     */
    private void sendOrAbort(SseEmitter emitter, String eventName, JSONObject payload) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(payload.toString(), MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            throw new SseClientAbortException(e);
        }
    }

    private void trySend(SseEmitter emitter, String eventName, JSONObject payload) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(payload.toString(), MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            log.debug("SSE 事件发送失败，客户端可能已断开：event={}", eventName, e);
        }
    }

    private JSONObject usageJson(DeepSeekClient.ChatResult result) {
        return JSONUtil.createObj()
                .set("promptTokens", result.getPromptTokens())
                .set("completionTokens", result.getCompletionTokens())
                .set("totalTokens", result.getTotalTokens());
    }

    private boolean isTimeout(Throwable throwable) {
        Throwable cause = throwable;
        while (cause != null) {
            if (cause instanceof InterruptedIOException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static class SseClientAbortException extends RuntimeException {
        SseClientAbortException(Throwable cause) {
            super(cause);
        }
    }
}
