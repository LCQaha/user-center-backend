package com.lcq.usercenterbackend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.error.ErrorCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** 在 MVC 异常处理器之外，统一输出鉴权失败 JSON。 */
@Component
public class SecurityErrorResponseWriter {

    private final ObjectMapper objectMapper;

    public SecurityErrorResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, int httpStatus, ErrorCode errorCode)
            throws IOException {
        response.setStatus(httpStatus);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), BaseResponse.error(errorCode));
    }
}
