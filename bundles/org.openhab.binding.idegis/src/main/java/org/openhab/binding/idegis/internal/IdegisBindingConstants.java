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

import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.core.thing.ThingTypeUID;

/**
 * The {@link IdegisBindingConstants} class defines common constants, which are used across the whole binding.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
public class IdegisBindingConstants {

    public static final String BINDING_ID = "idegis";

    public static final ThingTypeUID THING_TYPE_CONTROLLER = new ThingTypeUID(BINDING_ID, "controller");

    /** Channel groups of the thing type, in the order of thing-types.xml. */
    public static final List<String> CHANNEL_GROUPS = List.of("status", "flow", "electrolysis", "ph", "chlorine",
            "temperature", "salt", "uv", "output1", "output2", "output3", "output4", "inputs");

    public static final String PROPERTY_PRODUCT_CODE = "productCode";
    public static final String PROPERTY_NOMINAL_PRODUCTION = "nominalProduction";
    public static final String PROPERTY_LOW_SALT_CAPABLE = "lowSaltCapable";
    public static final String PROPERTY_TECHNOLOGIES = "technologies";
    public static final String PROPERTY_TECHNOLOGIES_ENABLED = "technologiesEnabled";

    /** The channel group type of a channel group; the four outputs share one type. */
    public static String groupType(String group) {
        return group.startsWith("output") ? "output" : group;
    }

    private IdegisBindingConstants() {
    }
}
