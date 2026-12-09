package com.tianji.learning.utils;

import lombok.Data;
import org.checkerframework.checker.nullness.qual.NonNull;

import java.time.Duration;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

@Data
public class DelayTask<D> implements Delayed {

    private D data;
    private long deadTime;

    public DelayTask(D data, Duration delayTime) {
        this.data = data;
        this.deadTime = System.nanoTime() + delayTime.toNanos();
    }

    @Override
    public long getDelay(@NonNull TimeUnit timeUnit) {
        long l = deadTime - System.nanoTime();
        return Math.max(0, l);
    }

    @Override
    public int compareTo(@NonNull Delayed delayed) {
        long diff = getDelay(TimeUnit.NANOSECONDS) - delayed.getDelay(TimeUnit.NANOSECONDS);
        if (diff > 0) {
            return 1;
        } else if (diff < 0) {
            return -1;
        } else {
            return 0;
        }
    }
}
