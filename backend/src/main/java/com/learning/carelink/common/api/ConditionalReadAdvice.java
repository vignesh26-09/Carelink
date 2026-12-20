package com.learning.carelink.common.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice
@RequiredArgsConstructor
public class ConditionalReadAdvice implements ResponseBodyAdvice<Object> {
    private final ObjectMapper json;

    @Override
    public boolean supports(MethodParameter returnType,Class<? extends HttpMessageConverter<?>> converter) {
        return returnType.getContainingClass().getPackageName().startsWith("com.learning.carelink.");
    }

    @Override
    public Object beforeBodyWrite(Object body,MethodParameter returnType,MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converter,ServerHttpRequest request,ServerHttpResponse response) {
        String path=request.getURI().getPath();
        if (request.getMethod()!=HttpMethod.GET || body==null || body instanceof ProblemDetail
                || !(body instanceof PageResponse<?> || path.equals("/api/dashboard") || path.equals("/api/v1/public/impact"))) return body;
        try {
            String tag='"'+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(body)))+'"';
            response.getHeaders().setETag(tag);
            response.getHeaders().setCacheControl(CacheControl.noCache().cachePrivate());
            if (request.getHeaders().getIfNoneMatch().stream().anyMatch(value->value.equals(tag)||value.equals("W/"+tag)||value.equals("*"))) {
                response.setStatusCode(HttpStatus.NOT_MODIFIED);
                return null;
            }
            return body;
        } catch (NoSuchAlgorithmException|com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Could not calculate response version.");
        }
    }
}
