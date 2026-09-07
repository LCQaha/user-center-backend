package com.lcq.usercenterbackend.user.exception;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;

/** 登录时携带用户可见封禁详情的业务异常。 */
public class AccountBannedException extends BusinessException {

    private static final long serialVersionUID = 1L;

    private final BanNoticeVO banNotice;

    public AccountBannedException(BanNoticeVO banNotice) {
        super(UserErrorCodeEnum.ACCOUNT_DISABLED);
        this.banNotice = banNotice;
    }

    public BanNoticeVO getBanNotice() {
        return banNotice;
    }
}
