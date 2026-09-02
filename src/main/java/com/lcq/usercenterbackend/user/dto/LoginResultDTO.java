package com.lcq.usercenterbackend.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * @author lcq
 * @version 1.0
 */
@Data
@AllArgsConstructor
public class LoginResultDTO {

    private Long userId;
    private String access;
}
