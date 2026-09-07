package com.lcq.usercenterbackend.user.service;

import com.lcq.usercenterbackend.user.dto.BanUserRequestDTO;
import com.lcq.usercenterbackend.user.dto.UnbanUserRequestDTO;
import com.lcq.usercenterbackend.user.vo.AdminBanRecordVO;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;

import java.util.List;

/** 账号封禁、解封及审计记录服务。 */
public interface UserBanService {

    void banUser(long operatorUserId, String targetAccount, BanUserRequestDTO request);

    void unbanUser(long operatorUserId, String targetAccount, UnbanUserRequestDTO request);

    List<AdminBanRecordVO> listBanRecords(long operatorUserId, String targetAccount);

    /**
     * 返回生效中的公开封禁信息；如果临时封禁已经到期，则同步恢复账号并返回 null。
     */
    BanNoticeVO resolveActiveBan(long userId);
}
