/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.onecta.internal.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 *
 * This class is responsible for providing a delay of data refresh after an update has been sent to Onecta.
 * If a new status has been sent to Onecta, it takes extra time for Onecta to process this.
 * To prevent e.g. the on/off button from going back to the old value after an update, a delay per data component is
 * required.
 * <p>
 * Commands and polling run in different threads, therefore this class is thread-safe.
 *
 * @author Alexander Drent - Initial contribution
 * @author Christian Schreiner - Made thread-safe
 *
 */
@NonNullByDefault
public class ChannelsRefreshDelay {

    private final Map<String, Long> delayEnds = new ConcurrentHashMap<>();
    private final long delayNanos;
    private final LongSupplier nanoTime;

    /**
     * @param delay the delay in milliseconds
     */
    public ChannelsRefreshDelay(long delay) {
        this(delay, System::nanoTime);
    }

    ChannelsRefreshDelay(long delay, LongSupplier nanoTime) {
        this.delayNanos = TimeUnit.MILLISECONDS.toNanos(delay);
        this.nanoTime = nanoTime;
    }

    public void add(String channel) {
        delayEnds.put(channel, nanoTime.getAsLong() + delayNanos);
    }

    /**
     * Ends the delay early, e.g. because the command failed.
     */
    public void remove(String channel) {
        delayEnds.remove(channel);
    }

    public boolean isDelayPassed(String channel) {
        Long delayEnd = delayEnds.get(channel);
        if (delayEnd == null) {
            return true;
        }
        if (delayEnd - nanoTime.getAsLong() > 0) {
            return false;
        }
        // keeps a delay that was started by a new command in the meantime
        delayEnds.remove(channel, delayEnd);
        return true;
    }
}
