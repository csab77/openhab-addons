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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.onecta.internal.api.Enums;
import org.openhab.binding.onecta.internal.api.OnectaConnectionClient;
import org.openhab.binding.onecta.internal.config.OnectaUnitConfiguration;
import org.openhab.binding.onecta.internal.exception.DaikinCommandRejectedException;
import org.openhab.binding.onecta.internal.exception.DaikinCommunicationException;
import org.openhab.binding.onecta.internal.service.ChannelsRefreshDelay;
import org.openhab.binding.onecta.internal.service.DataTransportService;
import org.openhab.binding.onecta.internal.type.TypeHandler;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link AbstractOnectaHandler} abstract for all Onecta Handlers
 *
 * @author Alexander Drent - Initial contribution
 * @author Christian Schreiner - Common handling of commands and polled data
 */
@NonNullByDefault
public abstract class AbstractOnectaHandler extends BaseThingHandler {

    private static final String PROPERTY_NAME = "name";

    private final Logger logger = LoggerFactory.getLogger(AbstractOnectaHandler.class);
    private final Enums.ManagementPoint managementPointType;
    // created with each initialization, because the configuration may have changed
    private volatile @Nullable DataTransportService dataTransportService;
    protected volatile ChannelsRefreshDelay channelsRefreshDelay = new ChannelsRefreshDelay(0);

    /**
     * @param managementPointType the part of the unit that is represented by the thing
     */
    protected AbstractOnectaHandler(Thing thing, Enums.ManagementPoint managementPointType) {
        super(thing);
        this.managementPointType = managementPointType;
    }

    @Override
    public void initialize() {
        OnectaUnitConfiguration config = getConfigAs(OnectaUnitConfiguration.class);
        if (config.unitID.isBlank()) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.missing-unit-id");
            return;
        }
        channelsRefreshDelay = new ChannelsRefreshDelay(TimeUnit.SECONDS.toMillis(config.refreshDelay));
        dataTransportService = new DataTransportService(config.unitID, managementPointType, this::getConnectionClient);
        updateStatus(ThingStatus.UNKNOWN);

        // otherwise the bridge refreshes the thing after its first successful poll
        Bridge bridge = getBridge();
        if (bridge != null && bridge.getStatus() == ThingStatus.ONLINE) {
            refreshDevice();
        }
    }

    @Override
    public void dispose() {
        dataTransportService = null;
        super.dispose();
    }

    /**
     * Takes over the data of the last poll.
     */
    public void refreshDevice() {
        DataTransportService data = dataTransportService;
        if (data == null) {
            // not initialized yet
            return;
        }
        data.refreshUnit(isOperationModeChanging());
        if (!data.isAvailable()) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.unknown-unit-id");
            return;
        }
        updateStatus(ThingStatus.ONLINE);
        Map<String, String> properties = editProperties();
        readProperties(data, (name, value) -> {
            if (value != null && !value.isEmpty()) {
                properties.put(name, value);
            }
        });
        updateProperties(properties);
        readStates(data, this::updateState);
    }

    /**
     * @return whether an operation mode was sent recently, so that the polled data may still contain the former one
     */
    protected boolean isOperationModeChanging() {
        return false;
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            refreshChannel(channelUID);
            return;
        }
        DataTransportService data = dataTransportService;
        if (data == null) {
            return;
        }

        String channelId = channelUID.getId();
        // before sending, because a poll can finish in the meantime
        channelsRefreshDelay.add(channelId);
        try {
            sendCommand(data, channelId, command);
            updateStatus(ThingStatus.ONLINE);
            return;
        } catch (DaikinCommandRejectedException e) {
            logger.warn("Cannot execute the command {} for {}: {}", command, channelUID, e.getMessage());
        } catch (DaikinCommunicationException e) {
            logger.debug("Failed to send the command {} for {}", command, channelUID, e);
            updateStatus(ThingStatusDetail.COMMUNICATION_ERROR, e.getMessage());
        }
        // the item already shows the value of the command
        channelsRefreshDelay.remove(channelId);
        refreshChannel(channelUID);
    }

    /**
     * Sends a command to the unit.
     *
     * @throws DaikinCommandRejectedException if the channel or the unit does not support the command
     * @throws DaikinCommunicationException if the command could not be sent
     */
    protected void sendCommand(DataTransportService data, String channelId, Command command)
            throws DaikinCommunicationException {
        throw new DaikinCommandRejectedException("The channel is read-only");
    }

    protected static Enums.OnOff toOnOff(Command command) throws DaikinCommandRejectedException {
        if (command instanceof OnOffType) {
            return command == OnOffType.ON ? Enums.OnOff.ON : Enums.OnOff.OFF;
        }
        throw new DaikinCommandRejectedException("ON or OFF expected");
    }

    protected static <E extends Enum<E>> E toEnum(Class<E> type, Command command)
            throws DaikinCommandRejectedException {
        E[] constants = Objects.requireNonNull(type.getEnumConstants());
        for (E constant : constants) {
            if (constant.name().equals(command.toString())) {
                return constant;
            }
        }
        throw new DaikinCommandRejectedException("One of " + Arrays.toString(constants) + " expected");
    }

    /**
     * @param command a temperature in any unit, or a number in °C
     */
    protected static float toCelsius(Command command) throws DaikinCommandRejectedException {
        if (command instanceof DecimalType number) {
            return number.floatValue();
        }
        if (command instanceof QuantityType<?> quantity) {
            QuantityType<?> celsius = quantity.toUnit(SIUnits.CELSIUS);
            if (celsius != null) {
                return celsius.floatValue();
            }
        }
        throw new DaikinCommandRejectedException("Temperature expected");
    }

    /**
     * Passes the static data of the unit to the consumer.
     */
    protected void readProperties(DataTransportService data, BiConsumer<String, @Nullable String> consumer) {
        consumer.accept(PROPERTY_NAME, data.getUnitName());
    }

    /**
     * Passes the state of each channel to the consumer, as far as it is known from the last poll. Channels whose
     * refresh is delayed after a command are left out.
     */
    protected abstract void readStates(DataTransportService data, BiConsumer<String, State> consumer);

    /**
     * Updates a single channel with the data of the last poll. The cloud is not contacted, because the number of
     * requests per day is limited.
     */
    protected void refreshChannel(ChannelUID channelUID) {
        DataTransportService data = dataTransportService;
        if (data == null || !data.isAvailable()) {
            return;
        }
        readStates(data, (channelId, state) -> {
            if (channelId.equals(channelUID.getId())) {
                updateState(channelId, state);
            }
        });
    }

    protected static void readConsumption(BiConsumer<String, State> consumer, String channelIdFormat,
            Float @Nullable [] consumption) {
        if (consumption != null) {
            for (int i = 0; i < consumption.length; i++) {
                consumer.accept(String.format(channelIdFormat, i),
                        TypeHandler.quantityType(consumption[i], Units.KILOWATT_HOUR));
            }
        }
    }

    /**
     * @param weekly the consumption of the days of the last week, followed by those of the current week
     */
    protected static State getCurrentDayConsumption(Float @Nullable [] weekly) {
        int index = 7 + LocalDate.now(ZoneId.systemDefault()).getDayOfWeek().getValue() - 1;
        return weekly == null || weekly.length <= index ? UnDefType.UNDEF
                : TypeHandler.quantityType(weekly[index], Units.KILOWATT_HOUR);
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
        return new QuantityType<>(Math.round(total * 10) / 10D, Units.KILOWATT_HOUR);
    }

    private static boolean isFirst2HoursOfYear() {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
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
}
