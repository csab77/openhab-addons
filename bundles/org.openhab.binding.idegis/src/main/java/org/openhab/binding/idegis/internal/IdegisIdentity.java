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

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.core.io.transport.modbus.ModbusRegisterArray;

/**
 * Identification of the controller, holding registers 0x02 to 0x0D.
 *
 * @param manufacturer manufacturer id, {@value #MANUFACTURER_IDEGIS} for all brands
 * @param productCode product code
 * @param nominalProduction nominal chlorine production of the electrolysis in g/h
 * @param implemented technologies the controller has (bits)
 * @param hardwareVersion hardware version of the board
 * @param firmwareVersion firmware version of the board
 * @param serialNumber serial number, three registers in hexadecimal notation
 * @param customerCode brand
 * @param enabled technologies enabled in the controller (bits)
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
record IdegisIdentity(int manufacturer, int productCode, int nominalProduction, int implemented, int hardwareVersion,
        int firmwareVersion, String serialNumber, int customerCode, int enabled) {

    static final int REGISTER_START = 0x02;
    static final int REGISTER_COUNT = 12;

    private static final int MANUFACTURER_IDEGIS = 178;
    private static final int ELECTROLYSIS = 1;
    private static final int LOW_SALT = 1 << 15;

    /**
     * @param data the {@link #REGISTER_COUNT} registers starting at {@link #REGISTER_START}
     */
    static IdegisIdentity of(ModbusRegisterArray data) {
        return new IdegisIdentity(data.getRegister(0) << 16 | data.getRegister(1), data.getRegister(2),
                data.getRegister(3), data.getRegister(4), data.getRegister(5), data.getRegister(6),
                "%04X%04X%04X".formatted(data.getRegister(7), data.getRegister(8), data.getRegister(9)),
                data.getRegister(10), data.getRegister(11));
    }

    /** Whether the answer comes from a supported controller, so that the technologies can be relied on. */
    boolean isPlausible() {
        return isManufacturedByIdegis() && implemented != 0;
    }

    boolean isManufacturedByIdegis() {
        return manufacturer == MANUFACTURER_IDEGIS;
    }

    Set<IdegisModule> modules() {
        Set<IdegisModule> modules = EnumSet.noneOf(IdegisModule.class);
        for (IdegisModule module : IdegisModule.values()) {
            if (module.isPresent(implemented, enabled)) {
                modules.add(module);
            }
        }
        return modules;
    }

    /** Whether the electrolysis can work with low salt concentration ("LS" models). */
    boolean isLowSaltCapable() {
        return (implemented & LOW_SALT) != 0;
    }

    /** Whether the electrolysis works in low salt mode; empty if the electrolysis is disabled (bit not valid). */
    Optional<Boolean> lowSaltMode() {
        return (enabled & ELECTROLYSIS) != 0 ? Optional.of((enabled & LOW_SALT) != 0) : Optional.empty();
    }

    String vendor() {
        return switch (customerCode) {
            case 0 -> "Idegis";
            case 1 -> "Astral";
            case 2 -> "Certikin";
            default -> "unknown (" + customerCode + ")";
        };
    }
}
