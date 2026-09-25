package com.lcq.usercenterbackend.security.session;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Redis 可用性判断，供 {@code @EnabledIf} 使用。
 *
 * <p>依赖真实 Redis 的用例在没有 Redis 的环境（例如 CI）应自动跳过，
 * 而不是让整个测试套件失败。可用 {@code -Dusercenter.test.redis=false} 强制跳过，
 * 或用 {@code -Dusercenter.test.redis=host:port} 指定地址。
 */
final class RedisAvailability {

    private static final String OVERRIDE_PROPERTY = "usercenter.test.redis";
    private static final String DEFAULT_ADDRESS = "localhost:6379";
    private static final int CONNECT_TIMEOUT_MS = 300;

    private RedisAvailability() {
    }

    /**
     * 供 {@code @EnabledIf("...RedisAvailability#isRedisAvailable")} 调用。
     *
     * <p>这里不读取 Spring Environment：条件评估发生在 Spring 上下文可用之前，
     * 因此地址通过系统属性传入，默认使用本机标准端口。
     */
    static boolean isRedisAvailable() {
        String address = System.getProperty(OVERRIDE_PROPERTY, DEFAULT_ADDRESS);
        if ("false".equalsIgnoreCase(address)) {
            return false;
        }
        if ("true".equalsIgnoreCase(address)) {
            address = DEFAULT_ADDRESS;
        }
        int separator = address.lastIndexOf(':');
        if (separator <= 0 || separator == address.length() - 1) {
            return false;
        }
        String host = address.substring(0, separator);
        int port;
        try {
            port = Integer.parseInt(address.substring(separator + 1));
        } catch (NumberFormatException exception) {
            return false;
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            return true;
        } catch (IOException exception) {
            return false;
        }
    }
}
