package com.lcq.usercenterbackend.user.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author lcq
 * @version 1.0
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CurrentUserVO {

    @JsonProperty("userid")
    private String userAccount;

    private String name;
    private String avatar;
    private String access;
}
