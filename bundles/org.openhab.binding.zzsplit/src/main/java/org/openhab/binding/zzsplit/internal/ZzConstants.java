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
package org.openhab.binding.zzsplit.internal;

import java.util.Set;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.core.thing.ThingTypeUID;

/**
 * The {@link ZzConstants} hold the thing type UIDs of the demo binding.
 *
 * The binding simulates a Modbus extension that was moved from the binding ID {@code modbus} to its own binding ID
 * {@code zzsplit}. The old thing types stay registered as hidden legacy types (see {@code legacy.xml}), so things
 * from existing {@code .things} files keep working and are migrated with {@code changeThingType}.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
public class ZzConstants {
    public static final String BINDING_ID = "zzsplit";
    public static final String LEGACY_BINDING_ID = "modbus";

    public static final ThingTypeUID DEVICE = new ThingTypeUID(BINDING_ID, "device");
    public static final ThingTypeUID WALLBOX = new ThingTypeUID(BINDING_ID, "wallbox");
    public static final ThingTypeUID LEGACY_DEVICE = new ThingTypeUID(LEGACY_BINDING_ID, "zzdevice");
    public static final ThingTypeUID LEGACY_WALLBOX = new ThingTypeUID(LEGACY_BINDING_ID, "zzwallbox");

    public static final Set<ThingTypeUID> BRIDGES = Set.of(DEVICE, LEGACY_DEVICE);
    public static final Set<ThingTypeUID> ALL = Set.of(DEVICE, WALLBOX, LEGACY_DEVICE, LEGACY_WALLBOX);

    public static boolean isLegacy(ThingTypeUID thingTypeUID) {
        return LEGACY_BINDING_ID.equals(thingTypeUID.getBindingId());
    }
}
