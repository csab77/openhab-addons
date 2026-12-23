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
import static org.openhab.binding.idegis.internal.IdegisChannel.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.OpenClosedType;
import org.openhab.core.library.types.PercentType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.types.Command;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;

/**
 * Tests for {@link IdegisCodec}; the register values are recordings of a Domotic 2 unless they are marked as made up.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
class IdegisCodecTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    private static State decode(IdegisChannel channel, Map<Integer, Integer> registers) {
        return IdegisCodec.decode(channel, address -> registers.getOrDefault(address, 0), ZONE);
    }

    private static Optional<Integer> encode(IdegisChannel channel, Command command, int old) {
        Optional<IntUnaryOperator> change = IdegisCodec.encode(channel, command);
        return change.isPresent() ? Optional.of(change.get().applyAsInt(old)) : Optional.empty();
    }

    @Test
    void numbersAreScaledAndHaveUnits() {
        assertEquals(new QuantityType<>("27.1 °C"), decode(TEMPERATURE_VALUE, Map.of(0xB1, 271)));
        assertEquals(new DecimalType("7.43"), decode(PH_VALUE, Map.of(0x51, 743)));
        assertEquals(new QuantityType<>("4.80 A"), decode(ELECTROLYSIS_CURRENT, Map.of(0x43, 480)));
        assertEquals(new QuantityType<>("6.44 V"), decode(ELECTROLYSIS_VOLTAGE, Map.of(0x44, 644)));
        assertEquals(new QuantityType<>("40 %"), decode(ELECTROLYSIS_PRODUCTION, Map.of(0x42, 40)));
        assertEquals(new QuantityType<>("77 g"), decode(ELECTROLYSIS_CHLORINE_TODAY, Map.of(0x46, 77)));
        assertEquals(new QuantityType<>("481 min"), decode(ELECTROLYSIS_RUNTIME_TODAY, Map.of(0x47, 481)));
        // made up, the recorded controller has no such module
        assertEquals(new QuantityType<>("1.59 ppm"), decode(CHLORINE_PPM, Map.of(0x83, 159)));
        assertEquals(new QuantityType<>("712 mV"), decode(CHLORINE_ORP, Map.of(0x81, 712)));
    }

    @Test
    void leastSignificantRegisterOfCountersComesFirst() {
        assertEquals(new QuantityType<>("7355 h"), decode(ELECTROLYSIS_TOTAL_HOURS, Map.of(0x48, 7355)));
        assertEquals(new QuantityType<>("72891 h"), decode(ELECTROLYSIS_TOTAL_HOURS, Map.of(0x48, 7355, 0x49, 1)));
        assertEquals(new QuantityType<>("4294967295 h"),
                decode(ELECTROLYSIS_TOTAL_HOURS, Map.of(0x48, 0xFFFF, 0x49, 0xFFFF)));
    }

    @Test
    void saltIsUndefinedWhileItCannotBeMeasured() {
        assertEquals(new QuantityType<>("2.80 kg/m³"), decode(SALT_VALUE, Map.of(0xC0, 32768, 0xC1, 280)));
        for (int status : new int[] { 3, 6, 7 }) { // without current and while the polarity changes
            assertEquals(UnDefType.UNDEF, decode(SALT_VALUE, Map.of(0xC0, status, 0xC1, 0)), "status " + status);
        }
    }

    @Test
    void unreliableFlagsOnlyConcernTheirMeasurement() { // made up
        for (int bit = 0; bit < 3; bit++) {
            assertEquals(UnDefType.UNDEF, decode(PH_VALUE, Map.of(0x50, 1 << bit, 0x51, 999)));
        }
        Map<Integer, Integer> orpInvalid = Map.of(0x80, 1 << 2, 0x81, 700, 0x83, 100);
        assertEquals(UnDefType.UNDEF, decode(CHLORINE_ORP, orpInvalid));
        assertEquals(new QuantityType<>("1.00 ppm"), decode(CHLORINE_PPM, orpInvalid));
        Map<Integer, Integer> ppmInvalid = Map.of(0x80, 1 << 1, 0x81, 700, 0x83, 100);
        assertEquals(new QuantityType<>("700 mV"), decode(CHLORINE_ORP, ppmInvalid));
        assertEquals(UnDefType.UNDEF, decode(CHLORINE_PPM, ppmInvalid));
    }

    @Test
    void statusBits() {
        Map<Integer, Integer> pumpOff = Map.of(0x20, 5, 0x24, 3, 0x40, 2);
        assertEquals(OnOffType.ON, decode(STATUS_ALARM, pumpOff));
        assertEquals(OnOffType.ON, decode(STATUS_TREATMENT_HALTED, pumpOff));
        assertEquals(OnOffType.ON, decode(FLOW_BUBBLE_ALARM, pumpOff));
        assertEquals(OnOffType.OFF, decode(FLOW_SWITCH_ALARM, pumpOff));
        assertEquals(OnOffType.OFF, decode(ELECTROLYSIS_RUNNING, pumpOff));
        assertEquals(OnOffType.ON, decode(ELECTROLYSIS_POLARITY_REVERSED, pumpOff));
        assertEquals(OnOffType.ON, decode(ELECTROLYSIS_RUNNING, Map.of(0x40, 32769)));
        assertEquals(OpenClosedType.CLOSED, decode(INPUTS_INPUT2, Map.of(0x100, 0b10)));
        assertEquals(OpenClosedType.OPEN, decode(INPUTS_INPUT1, Map.of(0x100, 0b10)));
    }

    @ParameterizedTest
    @CsvSource({ "819,OFF", "17203,ON", "33587,AUTO", "49971,AUTO" })
    void outputMode(int register, String mode) {
        assertEquals(new StringType(mode), decode(OUTPUT1_MODE, Map.of(0x110, register)));
    }

    @ParameterizedTest
    @CsvSource({ "819,ON,17203", "17203,OFF,819", "17203,AUTO,33587", "33587,ON,17203", "33587,OFF,819",
            "33587,AUTO,33587" })
    void outputModeKeepsTheWeeklyPrograms(int old, String mode, int expected) {
        assertEquals(Optional.of(expected), encode(OUTPUT1_MODE, new StringType(mode), old));
    }

    @Test
    void resetSetsOnlyItsBit() {
        assertEquals(Optional.of(5696 | 1 << 13), encode(PH_RESET_PUMP_STOP, OnOffType.ON, 5696));
        assertEquals(Optional.empty(), encode(PH_RESET_PUMP_STOP, OnOffType.OFF, 5696));
    }

    @Test
    void setpointsAreConvertedToTheUnitOfTheRegister() {
        assertEquals(Optional.of(40), encode(ELECTROLYSIS_SETPOINT, new QuantityType<>("40 %"), 0));
        assertEquals(Optional.of(40), encode(ELECTROLYSIS_SETPOINT, new DecimalType(40), 0));
        assertEquals(Optional.of(40), encode(ELECTROLYSIS_SETPOINT, new PercentType(40), 0));
        assertEquals(Optional.of(40), encode(ELECTROLYSIS_SETPOINT, new QuantityType<>("0.4"), 0));
        assertEquals(Optional.of(725), encode(PH_SETPOINT, new DecimalType("7.25"), 0));
        assertEquals(Optional.of(725), encode(PH_SETPOINT, new QuantityType<>("7.25"), 0));
        assertEquals(Optional.of(200), encode(TEMPERATURE_LOW_THRESHOLD, new QuantityType<>("68 °F"), 0));
        assertEquals(Optional.of(700), encode(CHLORINE_ORP_SETPOINT, new QuantityType<>("0.7 V"), 0));
        assertEquals(Optional.of(150), encode(SALT_LOW_THRESHOLD, new QuantityType<>("1.5 g/l"), 0));
    }

    @Test
    void temperatureBelowZero() { // made up
        assertEquals(new QuantityType<>("-1.0 °C"), decode(TEMPERATURE_VALUE, Map.of(0xB1, 0xFFF6)));
    }

    @Test
    void valuesOutOfRangeAreRejected() {
        for (String value : new String[] { "-1", "101", "4294967336" }) { // the last one is 2^32 + 40
            assertEquals(Optional.empty(), encode(ELECTROLYSIS_SETPOINT, new DecimalType(new BigDecimal(value)), 0),
                    value);
        }
        assertEquals(Optional.of(700), encode(PH_SETPOINT, new DecimalType("7.00"), 0));
        assertEquals(Optional.of(780), encode(PH_SETPOINT, new DecimalType("7.80"), 0));
        assertEquals(Optional.empty(), encode(PH_SETPOINT, new DecimalType("6.99"), 0));
        assertEquals(Optional.empty(), encode(PH_SETPOINT, new DecimalType("7.81"), 0));
        assertEquals(Optional.of(600), encode(CHLORINE_ORP_SETPOINT, new QuantityType<>("600 mV"), 0));
        assertEquals(Optional.of(850), encode(CHLORINE_ORP_SETPOINT, new QuantityType<>("850 mV"), 0));
        assertEquals(Optional.empty(), encode(CHLORINE_ORP_SETPOINT, new QuantityType<>("599 mV"), 0));
        assertEquals(Optional.empty(), encode(CHLORINE_ORP_SETPOINT, new QuantityType<>("851 mV"), 0));
        assertEquals(Optional.of(25), encode(CHLORINE_PPM_SETPOINT, new QuantityType<>("0.25 ppm"), 0));
        assertEquals(Optional.of(300), encode(CHLORINE_PPM_SETPOINT, new QuantityType<>("3 ppm"), 0));
        assertEquals(Optional.empty(), encode(CHLORINE_PPM_SETPOINT, new QuantityType<>("0.24 ppm"), 0));
        assertEquals(Optional.empty(), encode(CHLORINE_PPM_SETPOINT, new QuantityType<>("3.01 ppm"), 0));
    }

    @Test
    void unsuitableCommandsAreRejected() {
        assertEquals(Optional.empty(), encode(ELECTROLYSIS_SETPOINT, new QuantityType<>("20 °C"), 0));
        assertEquals(Optional.empty(), encode(ELECTROLYSIS_SETPOINT, OnOffType.ON, 0));
        assertEquals(Optional.empty(), encode(OUTPUT1_MODE, new StringType("on"), 0));
        assertEquals(Optional.empty(), encode(TEMPERATURE_VALUE, new QuantityType<>("20 °C"), 0), "read only");
    }

    @Test
    void clock() {
        assertEquals(new DateTimeType(LocalDateTime.of(2026, 12, 23, 12, 40, 50).atZone(ZONE)),
                decode(STATUS_CLOCK, Map.of(0xF0, 6668, 0xF1, 5900, 0xF2, 10290)));
    }

    @Test
    void invalidClockIsUndefined() {
        assertEquals(UnDefType.UNDEF, decode(STATUS_CLOCK, Map.of()));
    }
}
