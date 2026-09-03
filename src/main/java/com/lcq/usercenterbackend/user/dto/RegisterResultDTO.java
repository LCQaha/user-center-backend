package com.lcq.usercenterbackend.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serializable;

@Data
@AllArgsConstructor
public class RegisterResultDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String userAccount;
}
