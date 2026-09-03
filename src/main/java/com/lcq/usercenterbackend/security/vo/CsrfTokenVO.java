package com.lcq.usercenterbackend.security.vo;

/** CSRF Token 响应，固定字段使用 VO 而不是 Map。 */
public class CsrfTokenVO {

    private final String headerName;
    private final String parameterName;
    private final String token;

    public CsrfTokenVO(String headerName, String parameterName, String token) {
        this.headerName = headerName;
        this.parameterName = parameterName;
        this.token = token;
    }

    public String getHeaderName() {
        return headerName;
    }

    public String getParameterName() {
        return parameterName;
    }

    public String getToken() {
        return token;
    }
}
