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

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Hardware modules of the controller, detected with the technology registers.
 * <p>
 * A module counts as present if the controller implements it (holding register 0x06), even if it is disabled in the
 * menu of the controller: channels must not disappear because someone switched off the electrolysis. The UV bit is
 * different, it only says that a UV lamp can be connected; it also has to be enabled (holding register 0x0D).
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
enum IdegisModule {
    ELECTROLYSIS(0, false),
    PH(1, false),
    ORP(2, false),
    PPM(3, false),
    TEMPERATURE(4, false),
    SALT(5, false),
    UV(6, true);

    private final int mask;
    private final boolean mustBeEnabled;

    IdegisModule(int bit, boolean mustBeEnabled) {
        this.mask = 1 << bit;
        this.mustBeEnabled = mustBeEnabled;
    }

    boolean isPresent(int implemented, int enabled) {
        return (implemented & mask) != 0 && (!mustBeEnabled || (enabled & mask) != 0);
    }
}
