package com.shiwensoft.frame.common.job.service;

import com.shiwensoft.frame.common.job.model.JobDefinition;

import org.springframework.scheduling.support.CronExpression;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

final class JobSchedules {

	// 保留暂停实例及 task_data；不删除任务，也不让调度线程轮询执行暂停任务。
	static final Instant PAUSED = Instant.parse("9999-01-01T00:00:00Z");

	static Instant next(JobDefinition job) {
		return job.enabled() ? next(job.cron(), job.zone()) : PAUSED;
	}


	private JobSchedules() {
	}

	static Instant next(String cron, String zone) {
		ZonedDateTime next = CronExpression.parse(cron).next(ZonedDateTime.now(ZoneId.of(zone)));
		if (next == null) {
			throw new IllegalArgumentException("Cron 没有后续执行时间");
		}
		return next.toInstant();
	}

}
