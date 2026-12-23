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

import java.util.Collection;
import java.util.Set;

import javax.measure.MetricPrefix;
import javax.measure.Unit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;

/**
 * Register map: the channels with their registers. Source is the Modbus table 1.62 of the manufacturer for "Elite
 * Connect" and "Control Connect".
 * <p>
 * The table has no limits for the setpoints of ORP and free chlorine. These are the control ranges from the data sheet
 * of the Domotic 2, which also confirms the limits of the pH setpoint.
 * <p>
 * Input and holding registers are separate: the same address has a different meaning in each of them.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
enum IdegisChannel {
    STATUS_ALARM("status", "alarm", Set.of(), input(0x20).bit(0)),
    STATUS_TREATMENT_HALTED("status", "treatment-halted", Set.of(), input(0x20).bit(2)),
    STATUS_CLOCK("status", "clock", Set.of(), holding(0xF0).clock()),
    FLOW_ALARM("flow", "alarm", Set.of(), input(0x24).bit(0)),
    FLOW_BUBBLE_ALARM("flow", "bubble-alarm", Set.of(), input(0x24).bit(1)),
    FLOW_SWITCH_ALARM("flow", "switch-alarm", Set.of(), input(0x24).bit(2)),
    ELECTROLYSIS_RUNNING("electrolysis", "running", Set.of(IdegisModule.ELECTROLYSIS), input(0x40).bit(0)),
    ELECTROLYSIS_LOW_SALT("electrolysis", "low-salt", Set.of(IdegisModule.ELECTROLYSIS), holding(0x0D).bit(15)),
    ELECTROLYSIS_SETPOINT("electrolysis", "setpoint", Set.of(IdegisModule.ELECTROLYSIS),
            holding(0x41).number(0, Units.PERCENT).writableIn(0, 100)),
    ELECTROLYSIS_COVER_SETPOINT("electrolysis", "cover-setpoint", Set.of(IdegisModule.ELECTROLYSIS),
            holding(0x42).number(0, Units.PERCENT).writableIn(0, 100)),
    ELECTROLYSIS_ACTIVE_SETPOINT("electrolysis", "active-setpoint", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x41).number(0, Units.PERCENT)),
    ELECTROLYSIS_PRODUCTION("electrolysis", "production", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x42).number(0, Units.PERCENT)),
    ELECTROLYSIS_CURRENT("electrolysis", "current", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x43).number(2, Units.AMPERE)),
    ELECTROLYSIS_VOLTAGE("electrolysis", "voltage", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x44).number(2, Units.VOLT)),
    ELECTROLYSIS_PRODUCTION_RATE("electrolysis", "production-rate", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x45).number(0, null)),
    ELECTROLYSIS_CHLORINE_TODAY("electrolysis", "chlorine-today", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x46).number(0, SIUnits.GRAM)),
    ELECTROLYSIS_CHLORINE_THIS_HOUR("electrolysis", "chlorine-this-hour", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x4D).number(0, SIUnits.GRAM)),
    ELECTROLYSIS_RUNTIME_TODAY("electrolysis", "runtime-today", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x47).number(0, Units.MINUTE)),
    ELECTROLYSIS_TOTAL_HOURS("electrolysis", "total-hours", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x48).number32(Units.HOUR)),
    ELECTROLYSIS_PARTIAL_HOURS("electrolysis", "partial-hours", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x4A).number32(Units.HOUR)),
    ELECTROLYSIS_POLARITY_REVERSED("electrolysis", "polarity-reversed", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x40).bit(1)),
    ELECTROLYSIS_COVER_CLOSED("electrolysis", "cover-closed", Set.of(IdegisModule.ELECTROLYSIS), input(0x40).bit(2)),
    ELECTROLYSIS_COVER_SETPOINT_ACTIVE("electrolysis", "cover-setpoint-active", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x40).bit(3)),
    ELECTROLYSIS_LIMIT_REACHED("electrolysis", "limit-reached", Set.of(IdegisModule.ELECTROLYSIS), input(0x40).bit(7)),
    ELECTROLYSIS_CHECK_CELL("electrolysis", "check-cell", Set.of(IdegisModule.ELECTROLYSIS), input(0x25).bit(0)),
    ELECTROLYSIS_LOW_CONDUCTIVITY("electrolysis", "low-conductivity", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x25).bit(1)),
    ELECTROLYSIS_HIGH_CONDUCTIVITY("electrolysis", "high-conductivity", Set.of(IdegisModule.ELECTROLYSIS),
            input(0x25).bit(2)),
    PH_VALUE("ph", "value", Set.of(IdegisModule.PH), input(0x51).number(2, null).invalidIf(0x50, 0b111)),
    PH_SETPOINT("ph", "setpoint", Set.of(IdegisModule.PH), holding(0x57).number(2, null).writableIn(700, 780)),
    PH_DOSING("ph", "dosing", Set.of(IdegisModule.PH), input(0x56).bit(0)),
    PH_RESET_PUMP_STOP("ph", "reset-pump-stop", Set.of(IdegisModule.PH), holding(0x56).bit(13).asWritable()),
    PH_PUMP_HOURS("ph", "pump-hours", Set.of(IdegisModule.PH), input(0x5A).number(0, Units.HOUR)),
    PH_LOW_ALARM("ph", "low-alarm", Set.of(IdegisModule.PH), input(0x26).bit(0)),
    PH_HIGH_ALARM("ph", "high-alarm", Set.of(IdegisModule.PH), input(0x26).bit(1)),
    PH_TANK_ALARM("ph", "tank-alarm", Set.of(IdegisModule.PH), input(0x26).bit(5)),
    PH_PUMP_STOP("ph", "pump-stop", Set.of(IdegisModule.PH), input(0x26).bit(6)),
    PH_BLOWN_FUSE("ph", "blown-fuse", Set.of(IdegisModule.PH), input(0x26).bit(7)),
    PH_CHECK_PUMP("ph", "check-pump", Set.of(IdegisModule.PH), input(0x26).bit(8)),
    CHLORINE_ORP("chlorine", "orp", Set.of(IdegisModule.ORP),
            input(0x81).number(0, MetricPrefix.MILLI(Units.VOLT)).invalidIf(0x80, 0b101100)),
    CHLORINE_ORP_SETPOINT("chlorine", "orp-setpoint", Set.of(IdegisModule.ORP),
            holding(0x87).number(0, MetricPrefix.MILLI(Units.VOLT)).writableIn(600, 850)),
    CHLORINE_PPM("chlorine", "ppm", Set.of(IdegisModule.PPM),
            input(0x83).number(2, Units.PARTS_PER_MILLION).invalidIf(0x80, 0b10011)),
    CHLORINE_PPM_SETPOINT("chlorine", "ppm-setpoint", Set.of(IdegisModule.PPM),
            holding(0x88).number(2, Units.PARTS_PER_MILLION).writableIn(25, 300)),
    CHLORINE_LOW_ORP_ALARM("chlorine", "low-orp-alarm", Set.of(IdegisModule.ORP), input(0x27).bit(0)),
    CHLORINE_HIGH_ORP_ALARM("chlorine", "high-orp-alarm", Set.of(IdegisModule.ORP), input(0x27).bit(1)),
    CHLORINE_LOW_PPM_ALARM("chlorine", "low-ppm-alarm", Set.of(IdegisModule.PPM), input(0x27).bit(2)),
    CHLORINE_HIGH_PPM_ALARM("chlorine", "high-ppm-alarm", Set.of(IdegisModule.PPM), input(0x27).bit(3)),
    CHLORINE_LOW_PROBE_CURRENT("chlorine", "low-probe-current", Set.of(IdegisModule.PPM), input(0x27).bit(4)),
    CHLORINE_HIGH_PROBE_CURRENT("chlorine", "high-probe-current", Set.of(IdegisModule.PPM), input(0x27).bit(5)),
    CHLORINE_TANK_ALARM("chlorine", "tank-alarm", Set.of(IdegisModule.ORP, IdegisModule.PPM), input(0x27).bit(6)),
    CHLORINE_PUMP_STOP("chlorine", "pump-stop", Set.of(IdegisModule.ORP, IdegisModule.PPM), input(0x27).bit(7)),
    CHLORINE_BLOWN_FUSE("chlorine", "blown-fuse", Set.of(IdegisModule.ORP, IdegisModule.PPM), input(0x27).bit(8)),
    CHLORINE_CHECK_PUMP("chlorine", "check-pump", Set.of(IdegisModule.ORP, IdegisModule.PPM), input(0x27).bit(9)),
    TEMPERATURE_VALUE("temperature", "value", Set.of(IdegisModule.TEMPERATURE),
            input(0xB1).signedNumber(1, SIUnits.CELSIUS)),
    TEMPERATURE_LOW_THRESHOLD("temperature", "low-threshold", Set.of(IdegisModule.TEMPERATURE),
            holding(0xB2).number(1, SIUnits.CELSIUS).writableIn(0, 500)),
    TEMPERATURE_HIGH_THRESHOLD("temperature", "high-threshold", Set.of(IdegisModule.TEMPERATURE),
            holding(0xB3).number(1, SIUnits.CELSIUS).writableIn(0, 500)),
    TEMPERATURE_LOW_ALARM("temperature", "low-alarm", Set.of(IdegisModule.TEMPERATURE), input(0x28).bit(0)),
    TEMPERATURE_HIGH_ALARM("temperature", "high-alarm", Set.of(IdegisModule.TEMPERATURE), input(0x28).bit(1)),
    SALT_VALUE("salt", "value", Set.of(IdegisModule.SALT),
            input(0xC1).number(2, Units.KILOGRAM_PER_CUBICMETRE).invalidIf(0xC0, 0b111)),
    SALT_LOW_THRESHOLD("salt", "low-threshold", Set.of(IdegisModule.SALT),
            holding(0xC2).number(2, Units.KILOGRAM_PER_CUBICMETRE).writableIn(0, 5000)),
    SALT_HIGH_THRESHOLD("salt", "high-threshold", Set.of(IdegisModule.SALT),
            holding(0xC3).number(2, Units.KILOGRAM_PER_CUBICMETRE).writableIn(0, 5000)),
    SALT_LOW_ALARM("salt", "low-alarm", Set.of(IdegisModule.SALT), input(0x29).bit(0)),
    SALT_HIGH_ALARM("salt", "high-alarm", Set.of(IdegisModule.SALT), input(0x29).bit(1)),
    UV_LAMP("uv", "lamp", Set.of(IdegisModule.UV), input(0xD4).bit(0)),
    UV_LAMP_HOURS("uv", "lamp-hours", Set.of(IdegisModule.UV), input(0xD9).number32(Units.HOUR)),
    UV_LAMP_IGNITIONS("uv", "lamp-ignitions", Set.of(IdegisModule.UV), input(0xD8).number(0, null)),
    UV_BALLAST_ALARM("uv", "ballast-alarm", Set.of(IdegisModule.UV), input(0x2A).bit(0)),
    UV_BLOWN_FUSE("uv", "blown-fuse", Set.of(IdegisModule.UV), input(0x2A).bit(1)),
    OUTPUT1_MODE("output1", "mode", Set.of(), holding(0x110).outputMode().asWritable()),
    OUTPUT1_STATE("output1", "state", Set.of(), input(0x110).bit(0)),
    OUTPUT2_MODE("output2", "mode", Set.of(), holding(0x118).outputMode().asWritable()),
    OUTPUT2_STATE("output2", "state", Set.of(), input(0x112).bit(0)),
    OUTPUT3_MODE("output3", "mode", Set.of(), holding(0x120).outputMode().asWritable()),
    OUTPUT3_STATE("output3", "state", Set.of(), input(0x114).bit(0)),
    OUTPUT4_MODE("output4", "mode", Set.of(), holding(0x128).outputMode().asWritable()),
    OUTPUT4_STATE("output4", "state", Set.of(), input(0x116).bit(0)),
    INPUTS_INPUT1("inputs", "input1", Set.of(), input(0x100).contact(0)),
    INPUTS_INPUT2("inputs", "input2", Set.of(), input(0x100).contact(1)),
    INPUTS_INPUT3("inputs", "input3", Set.of(), input(0x100).contact(2)),
    INPUTS_INPUT4("inputs", "input4", Set.of(), input(0x100).contact(3));

    /** Kind of value. */
    enum Format {
        SWITCH,
        CONTACT,
        NUMBER,
        SIGNED_NUMBER,
        NUMBER_32,
        OUTPUT_MODE,
        CLOCK
    }

    /** Raw values a command may write, limits included. */
    record Range(int min, int max) {
    }

    /**
     * @param mask bits of a switch or contact
     * @param invalidRegister register whose {@code invalidMask} bits mark the value as invalid
     */
    private record Mapping(boolean holding, int register, Format format, int mask, int decimals, @Nullable Unit<?> unit,
            int invalidRegister, int invalidMask, boolean writable, @Nullable Range range) {

        private Mapping(boolean holding, int register) {
            this(holding, register, Format.SWITCH, 0, 0, null, register, 0, false, null);
        }

        private Mapping as(Format format, int mask, int decimals, @Nullable Unit<?> unit) {
            return new Mapping(holding, register, format, mask, decimals, unit, register, 0, false, null);
        }

        Mapping bit(int bit) {
            return as(Format.SWITCH, 1 << bit, 0, null);
        }

        Mapping contact(int bit) {
            return as(Format.CONTACT, 1 << bit, 0, null);
        }

        Mapping number(int decimals, @Nullable Unit<?> unit) {
            return as(Format.NUMBER, 0, decimals, unit);
        }

        /** Not specified in the table, but a value above 32767 cannot be a valid unsigned one. */
        Mapping signedNumber(int decimals, Unit<?> unit) {
            return as(Format.SIGNED_NUMBER, 0, decimals, unit);
        }

        Mapping number32(Unit<?> unit) {
            return as(Format.NUMBER_32, 0, 0, unit);
        }

        Mapping outputMode() {
            return as(Format.OUTPUT_MODE, 0, 0, null);
        }

        Mapping clock() {
            return as(Format.CLOCK, 0, 0, null);
        }

        Mapping invalidIf(int register, int mask) {
            return new Mapping(holding, this.register, format, this.mask, decimals, unit, register, mask, writable,
                    range);
        }

        Mapping asWritable() {
            return new Mapping(holding, register, format, mask, decimals, unit, invalidRegister, invalidMask, true,
                    null);
        }

        Mapping writableIn(int min, int max) {
            return new Mapping(holding, register, format, mask, decimals, unit, invalidRegister, invalidMask, true,
                    new Range(min, max));
        }
    }

    private static final int FIRST_OUTPUT_REGISTER = 0x110;

    private final String group;
    private final String id;
    private final Set<IdegisModule> modules;
    private final Mapping mapping;

    IdegisChannel(String group, String id, Set<IdegisModule> modules, Mapping mapping) {
        this.group = group;
        this.id = id;
        this.modules = modules;
        this.mapping = mapping;
    }

    private static Mapping input(int register) {
        return new Mapping(false, register);
    }

    private static Mapping holding(int register) {
        return new Mapping(true, register);
    }

    String group() {
        return group;
    }

    String id() {
        return id;
    }

    /** Whether the channel exists on a controller with these modules. */
    boolean isSupported(Collection<IdegisModule> present) {
        return modules.isEmpty() || modules.stream().anyMatch(present::contains);
    }

    boolean isHolding() {
        return mapping.holding();
    }

    /** Settings change rarely and are read with the slow poll interval, except the mode of the outputs. */
    boolean isSlow() {
        return mapping.holding() && mapping.register() < FIRST_OUTPUT_REGISTER;
    }

    int register() {
        return mapping.register();
    }

    int firstRegister() {
        return Math.min(mapping.register(), mapping.invalidRegister());
    }

    int lastRegister() {
        return mapping.register() + switch (mapping.format()) {
            case NUMBER_32 -> 1;
            case CLOCK -> 2;
            default -> 0;
        };
    }

    Format format() {
        return mapping.format();
    }

    int mask() {
        return mapping.mask();
    }

    int decimals() {
        return mapping.decimals();
    }

    @Nullable
    Unit<?> unit() {
        return mapping.unit();
    }

    int invalidRegister() {
        return mapping.invalidRegister();
    }

    int invalidMask() {
        return mapping.invalidMask();
    }

    boolean isWritable() {
        return mapping.writable();
    }

    @Nullable
    Range range() {
        return mapping.range();
    }
}
