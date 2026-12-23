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

import static org.openhab.binding.onecta.internal.constants.OnectaClimateControlConstants.*;
import static org.openhab.binding.onecta.internal.constants.OnectaClimateControlConstants.CHANNEL_AC_ENERGY_HEATING_CURRENT_DAY;
import static org.openhab.binding.onecta.internal.constants.OnectaClimateControlConstants.CHANNEL_AC_ENERGY_HEATING_CURRENT_YEAR;
import static org.openhab.binding.onecta.internal.constants.OnectaWaterTankConstants.*;

import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.binding.onecta.internal.api.Enums;
import org.openhab.binding.onecta.internal.exception.DaikinCommunicationException;
import org.openhab.binding.onecta.internal.service.ChannelsRefreshDelay;
import org.openhab.binding.onecta.internal.service.DataTransportService;
import org.openhab.binding.onecta.internal.type.TypeHandler;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link OnectaWaterTankHandler} is responsible for handling commands, which are
 * sent to one of the channels.
 *
 * @author Alexander Drent - Initial contribution
 */
@NonNullByDefault
public class OnectaWaterTankHandler extends AbstractOnectaHandler {

    private final Logger logger = LoggerFactory.getLogger(OnectaWaterTankHandler.class);

    private final DataTransportService dataTransService;
    private volatile ChannelsRefreshDelay channelsRefreshDelay = new ChannelsRefreshDelay(0);

    public OnectaWaterTankHandler(Thing thing) {
        super(thing);
        dataTransService = new DataTransportService(getUnitID(), Enums.ManagementPoint.WATERTANK,
                this::getConnectionClient);
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            refreshChannel(channelUID);
            return;
        }

        try {
            channelsRefreshDelay.add(channelUID.getId());
            switch (channelUID.getId()) {
                case CHANNEL_HWT_POWER:
                    if (command instanceof OnOffType) {
                        dataTransService.setPowerOnOff(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_HWT_POWERFUL_MODE:
                    if (command instanceof OnOffType) {
                        dataTransService.setPowerfulModeOnOff(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_HWT_SETTEMP:
                    if (command instanceof QuantityType) {
                        dataTransService.setCurrentTankTemperatureSet(((QuantityType<?>) command).floatValue());
                    }
                    break;
            }

            updateStatus(ThingStatus.ONLINE);
        } catch (DaikinCommunicationException | RuntimeException e) {
            logger.debug("Failed to send command {} to {}", command, channelUID, e);
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR, e.getMessage());
        }
    }

    @Override
    public void initialize() {
        channelsRefreshDelay = new ChannelsRefreshDelay(
                Long.parseLong(thing.getConfiguration().get("refreshDelay").toString()) * 1000);
        updateStatus(ThingStatus.UNKNOWN);
        thing.setProperty(PROPERTY_HWT_NAME, "");
        dataTransService.refreshUnit();
        if (dataTransService.isAvailable()) {
            refreshDevice();
        }
    }

    @Override
    public void refreshDevice() {
        dataTransService.refreshUnit();

        if (dataTransService.isAvailable()) {
            logger.debug("refreshDevice : {}, {}", dataTransService.getManagementPointType(),
                    dataTransService.getUnitName());

            updateStatus(ThingStatus.ONLINE);
            getThing().setProperty(PROPERTY_HWT_NAME, dataTransService.getUnitName());
            readStates(this::updateState);
        } else {
            updateStatus(ThingStatus.UNKNOWN, ThingStatusDetail.CONFIGURATION_ERROR, "@text/unknown.unitid-not-exists");
        }
    }

    @Override
    protected void readStates(BiConsumer<String, State> consumer) {
        if (!dataTransService.isAvailable()) {
            return;
        }

        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_POWER)) {
            consumer.accept(CHANNEL_HWT_POWER, getCurrentOnOff());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_OPERATION_MODE)) {
            consumer.accept(CHANNEL_HWT_OPERATION_MODE, getCurrentOperationMode());
        }

        consumer.accept(CHANNEL_HWT_ERRORCODE, getErrorState());
        consumer.accept(CHANNEL_HWT_IS_IN_EMERGENCY_STATE, getIsInEmergencyState());
        consumer.accept(CHANNEL_HWT_IS_IN_ERROR_STATE, getIsInErrorState());
        consumer.accept(CHANNEL_HWT_IS_IN_INSTALLER_STATE, getIsInInstallerState());
        consumer.accept(CHANNEL_HWT_IS_IN_WARNING_STATE, getIsInWarningState());

        consumer.accept(CHANNEL_HWT_IS_HOLIDAY_MODE_ACTIVE, getIsHolidayModeActive());
        consumer.accept(CHANNEL_HWT_POWERFUL_MODE, getPowerfulMode());

        consumer.accept(CHANNEL_HWT_HEATUP_MODE, getHeatupMode());
        consumer.accept(CHANNEL_HWT_TANK_TEMPERATURE, getTankTemperatur());
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_SETTEMP)) {
            consumer.accept(CHANNEL_HWT_SETTEMP, getCurrentTankTemperatureSet());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_SETTEMP_MIN)) {
            consumer.accept(CHANNEL_HWT_SETTEMP_MIN, getCurrentTankTemperatureSetMin());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_SETTEMP_MAX)) {
            consumer.accept(CHANNEL_HWT_SETTEMP_MAX, getCurrentTankTemperatureSetMax());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_HWT_SETTEMP_STEP)) {
            consumer.accept(CHANNEL_HWT_SETTEMP_STEP, getCurrentTankTemperatureSetStep());
        }

        consumer.accept(CHANNEL_HWT_SETPOINT_MODE, getSetpointMode());

        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_DAY, dataTransService.getConsumptionHeatingDay());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_WEEK, dataTransService.getConsumptionHeatingWeek());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_MONTH, dataTransService.getConsumptionHeatingMonth());

        // calculate current day and year energy consumption
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_DAY,
                getCurrentDayConsumption(dataTransService.getConsumptionHeatingWeek()));
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_YEAR,
                getCurrentYearConsumption(dataTransService.getConsumptionHeatingMonth()));
    }

    private State getCurrentOnOff() {
        return TypeHandler.onOffType(dataTransService.getPowerOnOff());
    }

    private State getCurrentOperationMode() {
        return TypeHandler.stringType(dataTransService.getCurrentOperationMode());
    }

    private State getSetpointMode() {
        return TypeHandler.stringType(dataTransService.getSetpointMode());
    }

    private State getIsHolidayModeActive() {
        return TypeHandler.onOffType(dataTransService.getIsHolidayModeActive());
    }

    private State getTankTemperatur() {
        return TypeHandler.decimalType(dataTransService.getTankTemperature());
    }

    private State getHeatupMode() {
        return TypeHandler.stringType(this.dataTransService.getHeatupMode());
    }

    private State getIsInErrorState() {
        return TypeHandler.onOffType(this.dataTransService.getIsInErrorState());
    }

    private State getErrorState() {
        return TypeHandler.stringType(this.dataTransService.getErrorCode());
    }

    private State getIsInEmergencyState() {
        return TypeHandler.onOffType(this.dataTransService.getIsInEmergencyState());
    }

    private State getIsInInstallerState() {
        return TypeHandler.onOffType(this.dataTransService.getIsInInstallerState());
    }

    private State getIsInWarningState() {
        return TypeHandler.onOffType(this.dataTransService.getIsInWarningState());
    }

    private State getPowerfulMode() {
        return TypeHandler.onOffType(this.dataTransService.getPowerfulModeOnOff());
    }

    private State getCurrentTankTemperatureSet() {
        return TypeHandler.decimalType(dataTransService.getCurrentTankTemperatureSet());
    }

    private State getCurrentTankTemperatureSetMin() {
        return TypeHandler.decimalType(dataTransService.getCurrentTankTemperatureSetMin());
    }

    private State getCurrentTankTemperatureSetMax() {
        return TypeHandler.decimalType(dataTransService.getCurrentTankTemperatureSetMax());
    }

    private State getCurrentTankTemperatureSetStep() {
        return TypeHandler.decimalType(dataTransService.getCurrentTankTemperatureSetStep());
    }
}
