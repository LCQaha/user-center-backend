package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.security.vo.CsrfTokenVO;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 为浏览器或其他 Session 客户端初始化 CSRF Token。 */
@RestController
@RequestMapping("/api/auth")
public class CsrfTokenController {

    @GetMapping("/csrf")
    public BaseResponse<CsrfTokenVO> csrf(CsrfToken csrfToken) {
        return BaseResponse.success(new CsrfTokenVO(
                csrfToken.getHeaderName(),
                csrfToken.getParameterName(),
                csrfToken.getToken()
        ));
    }
}
