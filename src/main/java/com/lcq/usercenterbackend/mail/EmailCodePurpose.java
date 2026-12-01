package com.lcq.usercenterbackend.mail;

enum EmailCodePurpose {
    REGISTER("register", "注册", "注册页"),
    BIND("bind", "绑定邮箱", "邮箱设置页"),
    RESET("reset", "重置密码", "找回密码页");

    final String key;
    final String action;
    final String page;

    EmailCodePurpose(String key, String action, String page) {
        this.key = key;
        this.action = action;
        this.page = page;
    }
}
