package com.rentora.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Scheduling is always on; each job decides for itself whether it runs (see RentJobs, OutboxDispatcher). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfig {}
