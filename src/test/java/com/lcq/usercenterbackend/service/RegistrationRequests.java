package com.lcq.usercenterbackend.service;

import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;

import java.util.UUID;

final class RegistrationRequests {

    private RegistrationRequests() {}

    static UserRegisterRequestDTO registration(String account, String nickname, String password, String confirm) {
        UserRegisterRequestDTO request = new UserRegisterRequestDTO();
        request.setUsername(account);
        request.setNickname(nickname);
        request.setPassword(password);
        request.setConfirm(confirm);
        request.setEmail(UUID.randomUUID() + "@example.test");
        request.setIssueId(UUID.randomUUID().toString().replace("-", ""));
        request.setCode("012345");
        return request;
    }
}
