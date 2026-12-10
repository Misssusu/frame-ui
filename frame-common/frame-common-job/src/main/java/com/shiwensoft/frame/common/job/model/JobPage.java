package com.shiwensoft.frame.common.job.model;

import java.util.List;

public record JobPage<T>(List<T> records, long total) {
}
