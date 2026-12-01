package com.lcq.usercenterbackend.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** 将找回邮件与变更通知移出请求和数据库提交线程。队列满时由调用方处理。 */
@Component
class MailDeliveryQueue {
    private static final Logger log = LoggerFactory.getLogger(MailDeliveryQueue.class);
    private final ThreadPoolExecutor workers;

    MailDeliveryQueue() {
        CustomizableThreadFactory threads = new CustomizableThreadFactory("usercenter-mail-");
        threads.setDaemon(true);
        workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(16), threads);
    }

    void submit(Runnable delivery) {
        workers.execute(() -> {
            try {
                delivery.run();
            } catch (RuntimeException ex) {
                log.warn("后台邮件任务失败 ({})", ex.getClass().getSimpleName());
            }
        });
    }

    @PreDestroy
    void stop() {
        workers.shutdownNow();
    }
}
