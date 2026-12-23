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
package org.openhab.binding.onecta.internal.handler;

import static org.openhab.binding.onecta.internal.constants.OnectaBridgeConstants.CONFIG_PAR_UNITID;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.onecta.internal.api.OnectaConnectionClient;
import org.openhab.binding.onecta.internal.type.TypeHandler;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;

/**
 * The {@link AbstractOnectaHandler} abstract for all Onecta Handlers
 *
 * @author Alexander Drent - Initial contribution
 */
@NonNullByDefault
public abstract class AbstractOnectaHandler extends BaseThingHandler {

    public AbstractOnectaHandler(Thing thing) {
        super(thing);
    }

    public abstract void refreshDevice();

    /**
     * Passes the state of each channel to the consumer, as far as it is known from the last poll. Channels whose
     * refresh is delayed after a command are left out.
     */
    protected abstract void readStates(BiConsumer<String, State> consumer);

    /**
     * Updates a single channel with the data of the last poll. The cloud is not contacted, because the number of
     * requests per day is limited.
     */
    protected void refreshChannel(ChannelUID channelUID) {
        readStates((channelId, state) -> {
            if (channelId.equals(channelUID.getId())) {
                updateState(channelId, state);
            }
        });
    }

    protected static void readConsumption(BiConsumer<String, State> consumer, String channelIdFormat,
            Float @Nullable [] consumption) {
        if (consumption != null) {
            for (int i = 0; i < consumption.length; i++) {
                consumer.accept(String.format(channelIdFormat, i), TypeHandler.decimalType(consumption[i]));
            }
        }
    }

    /**
     * @param weekly the consumption of the days of the last week, followed by those of the current week
     */
    protected static State getCurrentDayConsumption(Float @Nullable [] weekly) {
        int index = 7 + LocalDate.now().getDayOfWeek().getValue() - 1;
        return weekly == null || weekly.length <= index ? UnDefType.UNDEF : TypeHandler.decimalType(weekly[index]);
    }

    /**
     * @param monthly the consumption of the months of the last year, followed by those of the current year
     */
    protected static State getCurrentYearConsumption(Float @Nullable [] monthly) {
        if (monthly == null || monthly.length < 24) {
            return UnDefType.UNDEF;
        }
        double total = 0;
        if (!isFirst2HoursOfYear()) {
            for (int i = 12; i < 24; i++) {
                Float consumption = monthly[i];
                if (consumption != null) {
                    total += consumption;
                }
            }
        }
        return new DecimalType(Math.round(total * 10) / 10D);
    }

    private static boolean isFirst2HoursOfYear() {
        LocalDateTime now = LocalDateTime.now();
        return now.getDayOfYear() == 1 && now.getHour() < 2;
    }

    /**
     * @return the connection client of the bridge, or {@code null} if the bridge is not available
     */
    protected @Nullable OnectaConnectionClient getConnectionClient() {
        Bridge bridge = getBridge();
        return bridge != null && bridge.getHandler() instanceof OnectaBridgeHandler bridgeHandler
                ? bridgeHandler.getConnectionClient()
                : null;
    }

    public String getUnitID() {
        Object unitId = thing.getConfiguration().get(CONFIG_PAR_UNITID);
        return unitId == null ? "" : unitId.toString();
    }
}
