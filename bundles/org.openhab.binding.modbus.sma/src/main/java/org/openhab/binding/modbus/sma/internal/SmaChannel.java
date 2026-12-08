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
package org.openhab.binding.modbus.sma.internal;

import static org.openhab.core.io.transport.modbus.ModbusConstants.ValueType.*;

import java.util.List;

import javax.measure.Unit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.io.transport.modbus.ModbusConstants.ValueType;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;

/**
 * The {@link SmaChannel} lists all channels of the SMA things with their candidate registers.
 * <p>
 * Derived from the SMA Modbus register lists.
 * <p>
 * Register addresses are the SMA register numbers as sent on the wire (no offset). Candidates are probed in
 * order during channel detection; the first one returning a valid value is used.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
enum SmaChannel {

    STATUS_HEALTH("status", "health", "sma-status-health", PollClass.FAST, NanPolicy.UNDEF, Detection.PERMANENT, false,
            false, false, null, reg(30201, UINT32, Format.TAGLIST)),
    STATUS_GRID_RELAY("status", "grid-relay", "sma-status-grid-relay", PollClass.FAST, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, null, reg(30217, UINT32, Format.TAGLIST)),
    STATUS_OPERATING_STATUS("status", "operating-status", "sma-status-operating-status", PollClass.FAST,
            NanPolicy.UNDEF, Detection.OPERATION, false, false, false, null, reg(40029, UINT32, Format.TAGLIST)),
    STATUS_RUN_STATUS("status", "run-status", "sma-status-run-status", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, null, reg(33003, UINT32, Format.TAGLIST)),
    STATUS_DERATING_REASON("status", "derating-reason", "sma-status-derating-reason", PollClass.FAST, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, null, reg(30219, UINT32, Format.TAGLIST)),
    STATUS_RECOMMENDED_ACTION("status", "recommended-action", "sma-status-recommended-action", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, null, reg(30211, UINT32, Format.TAGLIST)),
    STATUS_EVENT_MESSAGE("status", "event-message", "sma-status-event-message", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, null, reg(30213, UINT32, Format.TAGLIST)),
    STATUS_CORRECTIVE_ACTION("status", "corrective-action", "sma-status-corrective-action", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, null, reg(30215, UINT32, Format.TAGLIST)),
    STATUS_GRID_CONNECTION("status", "grid-connection", "sma-status-grid-connection", PollClass.SLOW, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, null, reg(30881, UINT32, Format.TAGLIST)),
    AC_ACTIVE_POWER("ac", "active-power", "sma-ac-active-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION,
            true, false, false, Units.WATT, reg(30775, INT32, Format.FIX0)),
    AC_ACTIVE_POWER_L1("ac", "active-power-l1", "sma-ac-active-power-l1", PollClass.FAST, NanPolicy.ZERO,
            Detection.OPERATION, false, false, false, Units.WATT, reg(30777, INT32, Format.FIX0)),
    AC_ACTIVE_POWER_L2("ac", "active-power-l2", "sma-ac-active-power-l2", PollClass.FAST, NanPolicy.ZERO,
            Detection.OPERATION, false, false, false, Units.WATT, reg(30779, INT32, Format.FIX0)),
    AC_ACTIVE_POWER_L3("ac", "active-power-l3", "sma-ac-active-power-l3", PollClass.FAST, NanPolicy.ZERO,
            Detection.OPERATION, false, false, false, Units.WATT, reg(30781, INT32, Format.FIX0)),
    AC_REACTIVE_POWER("ac", "reactive-power", "sma-ac-reactive-power", PollClass.FAST, NanPolicy.ZERO,
            Detection.OPERATION, false, false, false, Units.VAR, reg(31497, INT32, Format.FIX0),
            reg(30805, INT32, Format.FIX0)),
    AC_APPARENT_POWER("ac", "apparent-power", "sma-ac-apparent-power", PollClass.FAST, NanPolicy.ZERO,
            Detection.OPERATION, false, false, false, Units.VOLT_AMPERE, reg(30813, INT32, Format.FIX0)),
    AC_CURRENT("ac", "current", "sma-ac-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(30795, UINT32, Format.FIX3)),
    AC_CURRENT_L1("ac", "current-l1", "sma-ac-current-l1", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false,
            false, false, Units.AMPERE, reg(30977, INT32, Format.FIX3)),
    AC_CURRENT_L2("ac", "current-l2", "sma-ac-current-l2", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false,
            false, false, Units.AMPERE, reg(30979, INT32, Format.FIX3)),
    AC_CURRENT_L3("ac", "current-l3", "sma-ac-current-l3", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false,
            false, false, Units.AMPERE, reg(30981, INT32, Format.FIX3)),
    AC_VOLTAGE_L1("ac", "voltage-l1", "sma-ac-voltage-l1", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30783, UINT32, Format.FIX2)),
    AC_VOLTAGE_L2("ac", "voltage-l2", "sma-ac-voltage-l2", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30785, UINT32, Format.FIX2)),
    AC_VOLTAGE_L3("ac", "voltage-l3", "sma-ac-voltage-l3", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30787, UINT32, Format.FIX2)),
    AC_VOLTAGE_L1_L2("ac", "voltage-l1-l2", "sma-ac-voltage-l1-l2", PollClass.FAST, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, Units.VOLT, reg(30789, UINT32, Format.FIX2)),
    AC_VOLTAGE_L2_L3("ac", "voltage-l2-l3", "sma-ac-voltage-l2-l3", PollClass.FAST, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, Units.VOLT, reg(30791, UINT32, Format.FIX2)),
    AC_VOLTAGE_L3_L1("ac", "voltage-l3-l1", "sma-ac-voltage-l3-l1", PollClass.FAST, NanPolicy.UNDEF,
            Detection.OPERATION, false, false, false, Units.VOLT, reg(30793, UINT32, Format.FIX2)),
    AC_FREQUENCY("ac", "frequency", "sma-ac-frequency", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.HERTZ, reg(30803, UINT32, Format.FIX2)),
    DC_A_CURRENT("dc-a", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(30769, INT32, Format.FIX3)),
    DC_A_VOLTAGE("dc-a", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30771, INT32, Format.FIX2)),
    DC_A_POWER("dc-a", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(30773, INT32, Format.FIX0)),
    DC_B_CURRENT("dc-b", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(30957, INT32, Format.FIX3)),
    DC_B_VOLTAGE("dc-b", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30959, INT32, Format.FIX2)),
    DC_B_POWER("dc-b", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(30961, INT32, Format.FIX0)),
    DC_C_CURRENT("dc-c", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(30963, INT32, Format.FIX3)),
    DC_C_VOLTAGE("dc-c", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30965, INT32, Format.FIX2)),
    DC_C_POWER("dc-c", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(30967, INT32, Format.FIX0)),
    DC_D_CURRENT("dc-d", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(30969, INT32, Format.FIX3)),
    DC_D_VOLTAGE("dc-d", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(30971, INT32, Format.FIX2)),
    DC_D_POWER("dc-d", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(30973, INT32, Format.FIX0)),
    DC_E_CURRENT("dc-e", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(31209, INT32, Format.FIX3)),
    DC_E_VOLTAGE("dc-e", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(31211, INT32, Format.FIX2)),
    DC_E_POWER("dc-e", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(31213, INT32, Format.FIX0)),
    DC_F_CURRENT("dc-f", "current", "sma-dc-current", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.AMPERE, reg(31215, INT32, Format.FIX3)),
    DC_F_VOLTAGE("dc-f", "voltage", "sma-dc-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.OPERATION, false,
            false, false, Units.VOLT, reg(31217, INT32, Format.FIX2)),
    DC_F_POWER("dc-f", "power", "sma-dc-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION, false, false,
            false, Units.WATT, reg(31219, INT32, Format.FIX0)),
    ENERGY_TOTAL_YIELD("energy", "total-yield", "sma-energy-total-yield", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(30513, UINT64, Format.FIX0),
            reg(30529, UINT32, Format.FIX0)),
    ENERGY_DAILY_YIELD("energy", "daily-yield", "sma-energy-daily-yield", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(30517, UINT64, Format.FIX0),
            reg(30535, UINT32, Format.FIX0)),
    ENERGY_OPERATING_TIME("energy", "operating-time", "sma-energy-operating-time", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, true, Units.SECOND, reg(30521, UINT64, Format.DURATION)),
    ENERGY_FEED_IN_TIME("energy", "feed-in-time", "sma-energy-feed-in-time", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, true, Units.SECOND, reg(30525, UINT64, Format.DURATION)),
    ENERGY_PV_TOTAL_YIELD("energy", "pv-total-yield", "sma-energy-pv-total-yield", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, true, Units.WATT_HOUR, reg(35471, UINT64, Format.FIX0)),
    ENERGY_PV_POWER("energy", "pv-power", "sma-energy-pv-power", PollClass.FAST, NanPolicy.ZERO, Detection.OPERATION,
            false, false, false, Units.WATT, reg(35469, UINT32, Format.FIX0)),
    METER_GRID_DRAW_POWER("meter", "grid-draw-power", "sma-meter-grid-draw-power", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, true, false, false, Units.WATT, reg(30865, INT32, Format.FIX0)),
    METER_GRID_FEED_IN_POWER("meter", "grid-feed-in-power", "sma-meter-grid-feed-in-power", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, true, false, false, Units.WATT, reg(30867, INT32, Format.FIX0)),
    METER_GRID_DRAW_ENERGY("meter", "grid-draw-energy", "sma-meter-grid-draw-energy", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, true, false, Units.WATT_HOUR, reg(30581, UINT32, Format.FIX0)),
    METER_GRID_FEED_IN_ENERGY("meter", "grid-feed-in-energy", "sma-meter-grid-feed-in-energy", PollClass.SLOW,
            NanPolicy.HOLD, Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(30583, UINT32, Format.FIX0)),
    METER_GRID_FREQUENCY("meter", "grid-frequency", "sma-meter-grid-frequency", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.HERTZ, reg(31447, UINT32, Format.FIX2)),
    METER_GRID_POWER_FACTOR("meter", "grid-power-factor", "sma-meter-grid-power-factor", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, null, reg(31433, UINT32, Format.FIX2)),
    METER_GRID_APPARENT_POWER("meter", "grid-apparent-power", "sma-meter-grid-apparent-power", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.VOLT_AMPERE,
            reg(31455, INT32, Format.FIX0)),
    METER_GRID_REACTIVE_POWER("meter", "grid-reactive-power", "sma-meter-grid-reactive-power", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.VAR, reg(31277, INT32, Format.FIX0)),
    METER_GRID_VOLTAGE_L1("meter", "grid-voltage-l1", "sma-meter-grid-voltage-l1", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.VOLT, reg(31253, UINT32, Format.FIX2)),
    METER_GRID_VOLTAGE_L2("meter", "grid-voltage-l2", "sma-meter-grid-voltage-l2", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.VOLT, reg(31255, UINT32, Format.FIX2)),
    METER_GRID_VOLTAGE_L3("meter", "grid-voltage-l3", "sma-meter-grid-voltage-l3", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.VOLT, reg(31257, UINT32, Format.FIX2)),
    METER_GRID_CURRENT_L1("meter", "grid-current-l1", "sma-meter-grid-current-l1", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.AMPERE, reg(31435, INT32, Format.FIX3)),
    METER_GRID_CURRENT_L2("meter", "grid-current-l2", "sma-meter-grid-current-l2", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.AMPERE, reg(31437, INT32, Format.FIX3)),
    METER_GRID_CURRENT_L3("meter", "grid-current-l3", "sma-meter-grid-current-l3", PollClass.FAST, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.AMPERE, reg(31439, INT32, Format.FIX3)),
    METER_GRID_DRAW_POWER_L1("meter", "grid-draw-power-l1", "sma-meter-grid-draw-power-l1", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31265, UINT32, Format.FIX0)),
    METER_GRID_DRAW_POWER_L2("meter", "grid-draw-power-l2", "sma-meter-grid-draw-power-l2", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31267, UINT32, Format.FIX0)),
    METER_GRID_DRAW_POWER_L3("meter", "grid-draw-power-l3", "sma-meter-grid-draw-power-l3", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31269, UINT32, Format.FIX0)),
    METER_GRID_FEED_IN_POWER_L1("meter", "grid-feed-in-power-l1", "sma-meter-grid-feed-in-power-l1", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31259, UINT32, Format.FIX0)),
    METER_GRID_FEED_IN_POWER_L2("meter", "grid-feed-in-power-l2", "sma-meter-grid-feed-in-power-l2", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31261, UINT32, Format.FIX0)),
    METER_GRID_FEED_IN_POWER_L3("meter", "grid-feed-in-power-l3", "sma-meter-grid-feed-in-power-l3", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, Units.WATT, reg(31263, UINT32, Format.FIX0)),
    BATTERY_STATE_OF_CHARGE("battery", "state-of-charge", "sma-battery-state-of-charge", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, true, false, Units.PERCENT, reg(30845, UINT32, Format.FIX0)),
    BATTERY_CURRENT("battery", "current", "sma-battery-current", PollClass.FAST, NanPolicy.ZERO, Detection.PERMANENT,
            false, false, false, Units.AMPERE, reg(30843, INT32, Format.FIX3)),
    BATTERY_VOLTAGE("battery", "voltage", "sma-battery-voltage", PollClass.FAST, NanPolicy.UNDEF, Detection.PERMANENT,
            false, false, false, Units.VOLT, reg(30851, UINT32, Format.FIX2)),
    BATTERY_CHARGE_POWER("battery", "charge-power", "sma-battery-charge-power", PollClass.FAST, NanPolicy.ZERO,
            Detection.PERMANENT, false, false, false, Units.WATT, reg(31393, UINT32, Format.FIX0)),
    BATTERY_DISCHARGE_POWER("battery", "discharge-power", "sma-battery-discharge-power", PollClass.FAST, NanPolicy.ZERO,
            Detection.PERMANENT, false, false, false, Units.WATT, reg(31395, UINT32, Format.FIX0)),
    BATTERY_OPERATING_STATUS("battery", "operating-status", "sma-battery-operating-status", PollClass.FAST,
            NanPolicy.UNDEF, Detection.PERMANENT, false, false, false, null, reg(30955, UINT32, Format.TAGLIST)),
    BATTERY_CAPACITY("battery", "capacity", "sma-battery-capacity", PollClass.SLOW, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.PERCENT, reg(30847, UINT32, Format.FIX0)),
    BATTERY_RATED_CAPACITY("battery", "rated-capacity", "sma-battery-rated-capacity", PollClass.SLOW, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(40187, UINT32, Format.FIX0)),
    BATTERY_TEMPERATURE("battery", "temperature", "sma-battery-temperature", PollClass.SLOW, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, SIUnits.CELSIUS, reg(30849, INT32, Format.TEMP)),
    BATTERY_HEALTH("battery", "health", "sma-battery-health", PollClass.SLOW, NanPolicy.UNDEF, Detection.PERMANENT,
            false, false, false, null, reg(31391, UINT32, Format.TAGLIST)),
    BATTERY_USAGE_AREA("battery", "usage-area", "sma-battery-usage-area", PollClass.SLOW, NanPolicy.UNDEF,
            Detection.PERMANENT, false, false, false, null, reg(31057, UINT32, Format.TAGLIST)),
    BATTERY_CHARGED_ENERGY("battery", "charged-energy", "sma-battery-charged-energy", PollClass.SLOW, NanPolicy.HOLD,
            Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(31397, UINT64, Format.FIX0)),
    BATTERY_DISCHARGED_ENERGY("battery", "discharged-energy", "sma-battery-discharged-energy", PollClass.SLOW,
            NanPolicy.HOLD, Detection.PERMANENT, false, false, false, Units.WATT_HOUR, reg(31401, UINT64, Format.FIX0)),
    DIAGNOSTICS_RESIDUAL_CURRENT("diagnostics", "residual-current", "sma-diagnostics-residual-current", PollClass.FAST,
            NanPolicy.UNDEF, Detection.OPERATION, false, false, false, Units.AMPERE, reg(31247, INT32, Format.FIX3)),
    DIAGNOSTICS_INSULATION_RESISTANCE("diagnostics", "insulation-resistance", "sma-diagnostics-insulation-resistance",
            PollClass.SLOW, NanPolicy.UNDEF, Detection.OPERATION, false, false, false, Units.OHM,
            reg(30225, UINT32, Format.FIX0)),
    DIAGNOSTICS_INTERNAL_TEMPERATURE("diagnostics", "internal-temperature", "sma-diagnostics-internal-temperature",
            PollClass.SLOW, NanPolicy.UNDEF, Detection.OPERATION, false, false, false, SIUnits.CELSIUS,
            reg(30953, INT32, Format.TEMP), reg(34113, INT32, Format.TEMP)),
    DIAGNOSTICS_GRID_CONNECTIONS("diagnostics", "grid-connections", "sma-diagnostics-grid-connections", PollClass.SLOW,
            NanPolicy.HOLD, Detection.PERMANENT, false, false, false, null, reg(30599, UINT32, Format.FIX0)),
    DIAGNOSTICS_EVENT_COUNT_USER("diagnostics", "event-count-user", "sma-diagnostics-event-count-user", PollClass.SLOW,
            NanPolicy.HOLD, Detection.PERMANENT, false, false, false, null, reg(30559, UINT32, Format.FIX0)),
    DIAGNOSTICS_EVENT_COUNT_INSTALLER("diagnostics", "event-count-installer", "sma-diagnostics-event-count-installer",
            PollClass.SLOW, NanPolicy.HOLD, Detection.PERMANENT, false, false, false, null,
            reg(30561, UINT32, Format.FIX0)),
    DIAGNOSTICS_EVENT_COUNT_SERVICE("diagnostics", "event-count-service", "sma-diagnostics-event-count-service",
            PollClass.SLOW, NanPolicy.HOLD, Detection.PERMANENT, false, false, false, null,
            reg(30563, UINT32, Format.FIX0));

    /** Poll class: FAST uses the thing's refresh interval, SLOW the slowRefresh interval. */
    public enum PollClass {
        FAST,
        SLOW
    }

    /** What to do when the inverter returns the SMA NaN value for the register's data type. */
    public enum NanPolicy {
        /**
         * Publish 0 while the inverter does not feed in (power and current: nothing flows), UNDEF otherwise.
         * SMA devices report NaN instead of 0 for these registers while their power stage is off.
         */
        ZERO,
        /** Publish UNDEF. */
        UNDEF,
        /** Keep the last state (counters). */
        HOLD
    }

    /** When the channel's availability can be decided. */
    public enum Detection {
        /** Valid around the clock if supported: decide at initialization. */
        PERMANENT,
        /** Only valid while feeding in: decide at the first poll in operation. */
        OPERATION
    }

    /** SMA data format with the number of decimal places. */
    public enum Format {
        FIX0(0),
        FIX1(1),
        FIX2(2),
        FIX3(3),
        FIX4(4),
        TEMP(1),
        DURATION(0),
        TAGLIST(0),
        RAW(0),
        FW(0);

        public final int decimals;

        Format(int decimals) {
            this.decimals = decimals;
        }
    }

    /** A candidate register: SMA address, data type and format. */
    public record Register(int address, ValueType type, Format format) {
        public int count() {
            return type.getBits() / 16;
        }

        public boolean isHolding() {
            return address >= 40000;
        }
    }

    private static Register reg(int address, ValueType type, Format format) {
        return new Register(address, type, format);
    }

    private final String groupId;
    private final String channelId;
    private final String channelTypeId;
    private final PollClass pollClass;
    private final NanPolicy nanPolicy;
    private final Detection detection;
    private final boolean balance;
    private final boolean indicator;
    private final boolean counter;
    private final @Nullable Unit<?> unit;
    private final List<Register> candidates;

    SmaChannel(String groupId, String channelId, String channelTypeId, PollClass pollClass, NanPolicy nanPolicy,
            Detection detection, boolean balance, boolean indicator, boolean counter, @Nullable Unit<?> unit,
            Register... candidates) {
        this.groupId = groupId;
        this.channelId = channelId;
        this.channelTypeId = channelTypeId;
        this.pollClass = pollClass;
        this.nanPolicy = nanPolicy;
        this.detection = detection;
        this.balance = balance;
        this.indicator = indicator;
        this.counter = counter;
        this.unit = unit;
        this.candidates = List.of(candidates);
    }

    public String getGroupId() {
        return groupId;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getChannelTypeId() {
        return channelTypeId;
    }

    public PollClass getPollClass() {
        return pollClass;
    }

    public NanPolicy getNanPolicy() {
        return nanPolicy;
    }

    public Detection getDetection() {
        return detection;
    }

    /** Part of the consistency group: must be read in the same request. */
    public boolean isBalance() {
        return balance;
    }

    /** Group indicator: if it returns NaN, the whole group is removed. */
    public boolean isIndicator() {
        return indicator;
    }

    /**
     * Lifetime counter (operating time, feed-in time): a running device never reports 0, so 0 counts as not
     * supported during detection. Some devices return 0 instead of NaN for registers outside their list.
     */
    public boolean isCounter() {
        return counter;
    }

    public @Nullable Unit<?> getUnit() {
        return unit;
    }

    public List<Register> getCandidates() {
        return candidates;
    }
}
