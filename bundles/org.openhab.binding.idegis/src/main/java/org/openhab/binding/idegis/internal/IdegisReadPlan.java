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
package org.openhab.binding.idegis.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Combines the registers of the channels to read requests.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
final class IdegisReadPlan {

    /** Registers of a gap that are read along: at 9600 baud a further request takes longer than these registers. */
    private static final int MAX_GAP = 16;
    private static final int MAX_LENGTH = 100;

    /**
     * Registers read with one request.
     *
     * @param holding holding registers (function 3) or input registers (function 4)
     * @param slow read with the slow poll interval
     */
    record Block(boolean holding, boolean slow, int start, int length, List<IdegisChannel> channels) {

        @Override
        public String toString() {
            return "%s registers 0x%02X-0x%02X".formatted(holding ? "holding" : "input", start, start + length - 1);
        }
    }

    /** The identification, always the first block to be read. */
    static final Block IDENTITY = new Block(true, true, IdegisIdentity.REGISTER_START, IdegisIdentity.REGISTER_COUNT,
            List.of(IdegisChannel.ELECTROLYSIS_LOW_SALT));

    private IdegisReadPlan() {
    }

    /**
     * @param channels channels to read; channels of the {@link #IDENTITY} block are left out
     * @param readGaps whether requests may contain registers no channel uses
     */
    static List<Block> build(Collection<IdegisChannel> channels, boolean readGaps) {
        int maxGap = readGaps ? MAX_GAP : 0;
        List<IdegisChannel> sorted = channels.stream().filter(c -> !IDENTITY.channels().contains(c))
                .sorted(Comparator.comparing(IdegisChannel::isHolding).thenComparing(IdegisChannel::isSlow)
                        .thenComparing(IdegisChannel::firstRegister))
                .toList();
        List<Block> blocks = new ArrayList<>();
        List<IdegisChannel> current = new ArrayList<>();
        int start = 0;
        int end = 0;
        for (IdegisChannel channel : sorted) {
            if (!current.isEmpty()) {
                IdegisChannel first = current.get(0);
                int newEnd = Math.max(end, channel.lastRegister());
                if (first.isHolding() != channel.isHolding() || first.isSlow() != channel.isSlow()
                        || channel.firstRegister() - end - 1 > maxGap || newEnd - start + 1 > MAX_LENGTH) {
                    blocks.add(block(current, start, end));
                    current = new ArrayList<>();
                }
            }
            if (current.isEmpty()) {
                start = channel.firstRegister();
                end = channel.lastRegister();
            }
            end = Math.max(end, channel.lastRegister());
            current.add(channel);
        }
        if (!current.isEmpty()) {
            blocks.add(block(current, start, end));
        }
        return blocks;
    }

    private static Block block(List<IdegisChannel> channels, int start, int end) {
        IdegisChannel first = channels.get(0);
        return new Block(first.isHolding(), first.isSlow(), start, end - start + 1, List.copyOf(channels));
    }
}
