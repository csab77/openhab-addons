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

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.core.io.transport.modbus.ModbusRegisterArray;

/**
 * Tests for {@link IdegisIdentity} and {@link IdegisModule}.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
class IdegisIdentityTest {

    /** Technologies of a real Domotic 2 LS. */
    private static final int DOMOTIC_LS = 39539;

    private static IdegisIdentity identity(int implemented, int enabled) {
        return IdegisIdentity
                .of(new ModbusRegisterArray(0, 178, 0x2016, 24, implemented, 3, 382, 0x12, 0x3456, 0x789A, 1, enabled));
    }

    @Test
    void fieldsAreReadFromTheirRegisters() {
        IdegisIdentity identity = identity(DOMOTIC_LS, 0x8033);

        assertTrue(identity.isPlausible());
        assertEquals(0x2016, identity.productCode());
        assertEquals(24, identity.nominalProduction());
        assertEquals(3, identity.hardwareVersion());
        assertEquals(382, identity.firmwareVersion());
        assertEquals("00123456789A", identity.serialNumber());
        assertEquals("Astral", identity.vendor());
    }

    @Test
    void modulesOfDomoticLowSalt() {
        IdegisIdentity identity = identity(DOMOTIC_LS, 0x8033);

        assertEquals(
                EnumSet.of(IdegisModule.ELECTROLYSIS, IdegisModule.PH, IdegisModule.TEMPERATURE, IdegisModule.SALT),
                identity.modules(), "a UV lamp can be connected but is not enabled");
        assertTrue(identity.isLowSaltCapable());
        assertEquals(Optional.of(true), identity.lowSaltMode());
    }

    @Test
    void lowSaltCapableControllerInNormalMode() {
        IdegisIdentity identity = identity(DOMOTIC_LS, 0x0033);

        assertTrue(identity.isLowSaltCapable());
        assertEquals(Optional.of(false), identity.lowSaltMode());
    }

    @Test
    void lowSaltModeIsUnknownWhileElectrolysisIsDisabled() {
        IdegisIdentity identity = identity(DOMOTIC_LS, 0x8032);

        assertTrue(identity.lowSaltMode().isEmpty());
        assertTrue(identity.modules().contains(IdegisModule.ELECTROLYSIS), "a disabled electrolysis is still present");
    }

    @Test
    void controllerWithoutElectrolysisAndEnabledUvLamp() {
        IdegisIdentity identity = identity(0b0101_1100, 0b0101_1100);

        assertEquals(Set.of(IdegisModule.ORP, IdegisModule.PPM, IdegisModule.TEMPERATURE, IdegisModule.UV),
                identity.modules());
        assertFalse(identity.isLowSaltCapable());
    }

    @Test
    void otherDevicesAreNotPlausible() {
        assertFalse(IdegisIdentity.of(new ModbusRegisterArray(1, 178, 0, 0, DOMOTIC_LS, 0, 0, 0, 0, 0, 0, 0))
                .isPlausible());
        assertFalse(IdegisIdentity.of(new ModbusRegisterArray(new int[12])).isPlausible());
        assertFalse(identity(0, 0).isPlausible());
    }
}
