package com.lcq.usercenterbackend.security;

public record PasswordResetEvent(long userId, String email) {}
