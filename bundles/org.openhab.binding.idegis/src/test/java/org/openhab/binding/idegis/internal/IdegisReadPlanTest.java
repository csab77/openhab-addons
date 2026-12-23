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

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openhab.binding.idegis.internal.IdegisReadPlan.Block;

/**
 * Tests for {@link IdegisReadPlan}.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
class IdegisReadPlanTest {

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void everyChannelIsReadOnceWithAllItsRegisters(boolean readGaps) {
        List<Block> blocks = IdegisReadPlan.build(List.of(IdegisChannel.values()), readGaps);

        for (IdegisChannel channel : IdegisChannel.values()) {
            List<Block> containing = Stream.concat(Stream.of(IdegisReadPlan.IDENTITY), blocks.stream())
                    .filter(block -> block.channels().contains(channel)).toList();
            assertEquals(1, containing.size(), channel.name());
            Block block = containing.get(0);
            assertEquals(channel.isHolding(), block.holding(), channel.name());
            assertTrue(channel.firstRegister() >= block.start(), channel.name());
            assertTrue(channel.lastRegister() < block.start() + block.length(), channel.name());
        }
        assertTrue(blocks.stream().allMatch(block -> block.length() <= 100));
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void gapsAreOnlyReadIfAllowed(boolean readGaps) {
        List<Block> blocks = IdegisReadPlan.build(List.of(IdegisChannel.values()), readGaps);

        boolean hasGaps = blocks.stream()
                .anyMatch(block -> !IntStream.range(block.start(), block.start() + block.length())
                        .allMatch(register -> block.channels().stream()
                                .anyMatch(c -> c.firstRegister() <= register && register <= c.lastRegister())));
        assertEquals(readGaps, hasGaps);
    }
}
