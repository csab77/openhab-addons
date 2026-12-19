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

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.binding.BaseBridgeHandler;
import org.openhab.core.types.Command;

/**
 * The {@link ZzDeviceHandler} stands for a device bridge below {@code modbus:tcp}, like the E3DC device. A thing
 * with the legacy type is migrated to the new type; otherwise the handler goes ONLINE and sets a fixed value.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
public class ZzDeviceHandler extends BaseBridgeHandler {

    public ZzDeviceHandler(Bridge bridge) {
        super(bridge);
    }

    @Override
    public void initialize() {
        if (ZzConstants.isLegacy(getThing().getThingTypeUID())) {
            changeThingType(ZzConstants.DEVICE, getConfig());
            return;
        }
        updateStatus(ThingStatus.ONLINE);
        updateState("value", new DecimalType(41));
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
    }
}
