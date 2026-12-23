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

import static org.junit.jupiter.api.Assertions.*;
import static org.openhab.binding.onecta.internal.constants.OnectaWaterTankConstants.*;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;

/**
 *
 * @author Alexander Drent - Initial contribution
 *
 */
@NonNullByDefault
public class ChannelsRefreshDelayTest {

    // starts close to the overflow, because System.nanoTime() may do so as well
    private final AtomicLong nanoTime = new AtomicLong(Long.MAX_VALUE - TimeUnit.MILLISECONDS.toNanos(1000));
    private final ChannelsRefreshDelay channelsRefreshDelay = new ChannelsRefreshDelay(2000, nanoTime::get);

    @Test
    public void channelWithoutCommandIsNotDelayed() {
        channelsRefreshDelay.add(CHANNEL_HWT_POWER);

        assertTrue(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_ERRORCODE));
    }

    @Test
    public void channelIsDelayedAfterACommand() {
        channelsRefreshDelay.add(CHANNEL_HWT_POWER);
        assertFalse(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));

        advance(1999);
        assertFalse(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));

        advance(1);
        assertTrue(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));
    }

    @Test
    public void newCommandRestartsTheDelay() {
        channelsRefreshDelay.add(CHANNEL_HWT_POWER);
        advance(1500);
        channelsRefreshDelay.add(CHANNEL_HWT_POWER);

        advance(1500);
        assertFalse(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));

        advance(500);
        assertTrue(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));
    }

    @Test
    public void removedDelayIsPassed() {
        channelsRefreshDelay.add(CHANNEL_HWT_POWER);

        channelsRefreshDelay.remove(CHANNEL_HWT_POWER);

        assertTrue(channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER));
    }

    private void advance(long millis) {
        nanoTime.addAndGet(TimeUnit.MILLISECONDS.toNanos(millis));
    }
}
