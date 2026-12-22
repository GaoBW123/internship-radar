package com.example.internshipradar.config;

public final class MessagingNames {

    public static final String JOB_EXCHANGE = "radar.job.exchange";
    public static final String JOB_QUEUE = "radar.job.queue";
    public static final String JOB_ROUTING_KEY = "job.changed";

    public static final String NOTIFY_EXCHANGE = "radar.notify.exchange";
    public static final String NOTIFY_QUEUE = "radar.notify.queue";
    public static final String NOTIFY_ROUTING_KEY = "notify.dispatch";

    private MessagingNames() {
    }
}
