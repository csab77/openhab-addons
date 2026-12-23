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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

import javax.measure.Unit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.idegis.internal.IdegisChannel.Range;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.OpenClosedType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.Units;
import org.openhab.core.types.Command;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;

/**
 * Converts register values to states and commands to register values.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
final class IdegisCodec {

    private static final int OUTPUT_AUTO = 1 << 15;
    private static final int OUTPUT_ON = 1 << 14;
    private static final int OUTPUT_MODE_MASK = OUTPUT_AUTO | OUTPUT_ON;

    private IdegisCodec() {
    }

    /**
     * @param registers value of a register by its address
     * @param zone time zone of the controller's clock
     */
    static State decode(IdegisChannel channel, IntUnaryOperator registers, ZoneId zone) {
        if (channel.invalidMask() != 0
                && (registers.applyAsInt(channel.invalidRegister()) & channel.invalidMask()) != 0) {
            return UnDefType.UNDEF;
        }
        int raw = registers.applyAsInt(channel.register());
        return switch (channel.format()) {
            case SWITCH -> OnOffType.from((raw & channel.mask()) != 0);
            case CONTACT -> (raw & channel.mask()) != 0 ? OpenClosedType.CLOSED : OpenClosedType.OPEN;
            case NUMBER -> number(BigDecimal.valueOf(raw, channel.decimals()), channel.unit());
            case SIGNED_NUMBER -> number(BigDecimal.valueOf((short) raw, channel.decimals()), channel.unit());
            case NUMBER_32 -> // least significant register first
                number(BigDecimal.valueOf((long) registers.applyAsInt(channel.register() + 1) << 16 | raw),
                        channel.unit());
            case OUTPUT_MODE ->
                new StringType((raw & OUTPUT_AUTO) != 0 ? "AUTO" : (raw & OUTPUT_ON) != 0 ? "ON" : "OFF");
            case CLOCK -> {
                Optional<LocalDateTime> time = decodeClock(registers, channel.register());
                yield time.isPresent() ? new DateTimeType(time.get().atZone(zone)) : UnDefType.UNDEF;
            }
        };
    }

    private static State number(BigDecimal value, @Nullable Unit<?> unit) {
        return unit == null ? new DecimalType(value) : new QuantityType<>(value, unit);
    }

    /**
     * Converts a command to the change of the channel's holding register; all other fields of the register are kept.
     *
     * @return empty if the channel does not support the command or the value is out of range
     */
    static Optional<IntUnaryOperator> encode(IdegisChannel channel, Command command) {
        if (!channel.isWritable()) {
            return Optional.empty();
        }
        return switch (channel.format()) {
            case SWITCH -> command == OnOffType.ON ? Optional.of(old -> old | channel.mask()) : Optional.empty();
            case NUMBER -> encodeNumber(channel, command).map(value -> old -> value);
            case OUTPUT_MODE -> encodeOutputMode(command.toString());
            default -> Optional.empty();
        };
    }

    private static Optional<Integer> encodeNumber(IdegisChannel channel, Command command) {
        Unit<?> unit = channel.unit();
        BigDecimal value = null;
        if (command instanceof QuantityType<?> quantity) {
            QuantityType<?> converted = quantity.toUnit(unit == null ? Units.ONE : unit);
            value = converted == null ? null : converted.toBigDecimal();
        } else if (command instanceof DecimalType decimal) {
            value = decimal.toBigDecimal();
        }
        Range range = channel.range();
        if (value == null || range == null) {
            return Optional.empty();
        }
        BigDecimal raw = value.movePointRight(channel.decimals()).setScale(0, RoundingMode.HALF_UP);
        return raw.compareTo(BigDecimal.valueOf(range.min())) < 0 || raw.compareTo(BigDecimal.valueOf(range.max())) > 0
                ? Optional.empty()
                : Optional.of(raw.intValue());
    }

    private static Optional<IntUnaryOperator> encodeOutputMode(String mode) {
        // the lower bits contain the weekly programs of the output
        return switch (mode) {
            case "OFF" -> Optional.of(old -> old & ~OUTPUT_MODE_MASK);
            case "ON" -> Optional.of(old -> old & ~OUTPUT_MODE_MASK | OUTPUT_ON);
            case "AUTO" -> Optional.of(old -> (old & OUTPUT_AUTO) != 0 ? old : old & ~OUTPUT_MODE_MASK | OUTPUT_AUTO);
            default -> Optional.empty();
        };
    }

    /** Year and month, day and hour, minute and second, one byte each; empty if they are no valid time. */
    private static Optional<LocalDateTime> decodeClock(IntUnaryOperator registers, int start) {
        int yearMonth = registers.applyAsInt(start);
        int dayHour = registers.applyAsInt(start + 1);
        int minuteSecond = registers.applyAsInt(start + 2);
        try {
            return Optional.of(LocalDateTime.of(2000 + (yearMonth >> 8), yearMonth & 0xFF, dayHour >> 8, dayHour & 0xFF,
                    minuteSecond >> 8, minuteSecond & 0xFF));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
