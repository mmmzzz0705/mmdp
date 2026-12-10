package com.hmdp.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Stream;

/**
 * AI 小助手反向代理：把前端请求转发到 Python Agent 服务（FastAPI + LangChain）。
 * 前端只需连 8081，鉴权与跨域统一由 Java 侧处理。
 */
@Slf4j
@RestController
@RequestMapping("/ai")
public class AiChatController {

    private final String baseUrl;
    private final HttpClient httpClient;
    private final RestClient restClient;

    public AiChatController(@Value("${ai.python.base-url:http://127.0.0.1:8000}") String baseUrl) {
        this.baseUrl = baseUrl;
        // uvicorn 不支持 h2c 升级，必须强制 HTTP/1.1，否则 body 会丢失（422）
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(90));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .build();
    }

    /**
     * 非流式对话（保留兼容）。
     * 原样转发前端 JSON，避免 Jackson 版本差异导致字段丢失。
     */
    @PostMapping(value = "/chat", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<?, ?> chat(@RequestBody String rawJson,
                          @RequestHeader(value = "authorization", required = false) String auth) {
        try {
            return restClient.post()
                    .uri("/ai/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-User-Token", auth == null ? "" : auth)
                    .body(rawJson)
                    .retrieve()
                    .body(Map.class);
        } catch (Exception e) {
            log.error("调用 Python Agent 失败: {}", e.getMessage());
            return Map.of(
                    "success", false,
                    "errorMsg", "AI 助手暂时不可用，请确认 Python 服务已启动（默认 127.0.0.1:8000）"
            );
        }
    }

    /**
     * 流式对话（SSE）：把 Python 的 text/event-stream 原样逐行转发给浏览器。
     * 不能用 SseEmitter 重新封装，否则事件格式与前端解析约定不一致。
     */
    @PostMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public StreamingResponseBody chatStream(@RequestBody String rawJson,
                                            @RequestHeader(value = "authorization", required = false) String auth) {
        final String token = auth == null ? "" : auth;
        return out -> {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/ai/chat/stream"))
                    .timeout(Duration.ofMinutes(3))
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .header("X-User-Token", token)
                    .POST(HttpRequest.BodyPublishers.ofString(rawJson, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<Stream<String>> response;
            try {
                response = httpClient.send(request, HttpResponse.BodyHandlers.ofLines());
            } catch (Exception e) {
                log.error("连接 Python Agent 失败: {}", e.getMessage());
                write(out, "data: {\"error\":\"AI 助手暂时不可用，请确认 Python 服务已启动\"}\n\n");
                return;
            }
            if (response.statusCode() != 200) {
                write(out, "data: {\"error\":\"AI 服务返回 " + response.statusCode() + "\"}\n\n");
                return;
            }
            try (Stream<String> lines = response.body()) {
                Iterator<String> it = lines.iterator();
                while (it.hasNext()) {
                    out.write(it.next().getBytes(StandardCharsets.UTF_8));
                    out.write('\n');
                    out.flush();
                }
            } catch (IOException e) {
                // 浏览器中途关闭连接属正常，不当作错误
                log.debug("客户端断开，停止转发: {}", e.getMessage());
            }
        };
    }

    @GetMapping("/health")
    public Map<?, ?> health() {
        try {
            return restClient.get().uri("/ai/health").retrieve().body(Map.class);
        } catch (Exception e) {
            return Map.of("status", "down", "errorMsg", String.valueOf(e.getMessage()));
        }
    }

    private static void write(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
