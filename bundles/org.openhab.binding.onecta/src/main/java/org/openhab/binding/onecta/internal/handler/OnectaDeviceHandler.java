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

import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.binding.onecta.internal.api.Enums;
import org.openhab.binding.onecta.internal.exception.DaikinCommunicationException;
import org.openhab.binding.onecta.internal.service.ChannelsRefreshDelay;
import org.openhab.binding.onecta.internal.service.DataTransportService;
import org.openhab.binding.onecta.internal.type.TypeHandler;
import org.openhab.core.library.types.*;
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
 * The {@link OnectaDeviceHandler} is responsible for handling commands, which are
 * sent to one of the channels.
 *
 * @author Alexander Drent - Initial contribution
 */
@NonNullByDefault
public class OnectaDeviceHandler extends AbstractOnectaHandler {
    public static final String PROPERTY_AC_NAME = "name";
    private final Logger logger = LoggerFactory.getLogger(OnectaDeviceHandler.class);

    private final DataTransportService dataTransService;
    private volatile ChannelsRefreshDelay channelsRefreshDelay = new ChannelsRefreshDelay(0);

    public OnectaDeviceHandler(Thing thing) {
        super(thing);
        this.dataTransService = new DataTransportService(getUnitID(), Enums.ManagementPoint.CLIMATECONTROL,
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
                case CHANNEL_AC_POWER:
                    if (command instanceof OnOffType) {
                        dataTransService.setPowerOnOff(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_POWERFULMODE:
                    if (command instanceof OnOffType) {
                        dataTransService.setPowerfulModeOnOff(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_OPERATIONMODE:
                    if (command instanceof StringType) {
                        dataTransService.setCurrentOperationMode(Enums.OperationMode.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_TEMP:
                    if (command instanceof QuantityType) {
                        dataTransService.setCurrentTemperatureSet(((QuantityType<?>) command).floatValue());
                    }
                    break;
                case CHANNEL_AC_FANSPEED:
                    if (command instanceof StringType) {
                        dataTransService.setFanSpeed(Enums.FanSpeed.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_FANMOVEMENT:
                    if (command instanceof StringType) {
                        dataTransService.setCurrentFanDirection(Enums.FanMovement.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_FANMOVEMENT_HOR:
                    if (command instanceof StringType) {
                        dataTransService.setCurrentFanDirectionHor(Enums.FanMovementHor.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_FANMOVEMENT_VER:
                    if (command instanceof StringType) {
                        dataTransService.setCurrentFanDirectionVer(Enums.FanMovementVer.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_ECONOMODE:
                    if (command instanceof OnOffType) {
                        dataTransService.setEconoMode(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_STREAMER:
                    if (command instanceof OnOffType) {
                        dataTransService.setStreamerMode(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_HOLIDAYMODE:
                    if (command instanceof OnOffType) {
                        dataTransService.setHolidayMode(Enums.OnOff.valueOf(command.toString()));
                    }
                    break;
                case CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET:
                    if (command instanceof QuantityType) {
                        dataTransService.setSetpointLeavingWaterOffset(((QuantityType<?>) command).intValue());
                    }
                    break;
                case CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP:
                    if (command instanceof QuantityType) {
                        dataTransService.setSetpointLeavingWaterTemperature(((QuantityType<?>) command).intValue());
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
        thing.setProperty(PROPERTY_AC_NAME, "");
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
            getThing().setProperty(PROPERTY_AC_NAME, dataTransService.getUnitName());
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

        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_POWER)) {
            consumer.accept(CHANNEL_AC_POWER, getPowerOnOff());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_POWERFULMODE)) {
            consumer.accept(CHANNEL_AC_POWERFULMODE, getPowerfulMode());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_OPERATIONMODE)) {
            consumer.accept(CHANNEL_AC_OPERATIONMODE, getCurrentOperationMode());
        }

        // Set Temp
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_TEMP)) {
            consumer.accept(CHANNEL_AC_TEMP, getCurrentTemperatureSet());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_TEMPMIN)) {
            consumer.accept(CHANNEL_AC_TEMPMIN, getCurrentTemperatureSetMin());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_TEMPMAX)) {
            consumer.accept(CHANNEL_AC_TEMPMAX, getCurrentTemperatureSetMax());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_TEMPSTEP)) {
            consumer.accept(CHANNEL_AC_TEMPSTEP, getCurrentTemperatureSetStep());
        }

        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET)) {
            consumer.accept(CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET, getSetpointLeavingWaterOffset());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP)) {
            consumer.accept(CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP, getSetpointLeavingWaterTemperature());
        }

        // Fan
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT, getCurrentFanDirection());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANSPEED)) {
            consumer.accept(CHANNEL_AC_FANSPEED, getCurrentFanspeed());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_ECONOMODE)) {
            consumer.accept(CHANNEL_AC_ECONOMODE, getEconoMode());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_STREAMER)) {
            consumer.accept(CHANNEL_AC_STREAMER, getStreamerMode());
        }

        consumer.accept(CHANNEL_INDOOR_TEMP, getIndoorTemperature());
        consumer.accept(CHANNEL_OUTDOOR_TEMP, getOutdoorTemperature());
        consumer.accept(CHANNEL_LEAVINGWATER_TEMP, getLeavingWaterTemperature());
        consumer.accept(CHANNEL_INDOOR_HUMIDITY, getIndoorHumidity());
        consumer.accept(CHANNEL_AC_TIMESTAMP, getTimeStamp());

        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT_HOR)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT_HOR, getCurrentFanDirectionHor());
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT_VER)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT_VER, getCurrentFanDirectionVer());
        }

        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_HOLIDAYMODE)) {
            consumer.accept(CHANNEL_AC_HOLIDAYMODE, getHolidayMode());
        }
        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_DAY, dataTransService.getConsumptionCoolingDay());
        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_WEEK, dataTransService.getConsumptionCoolingWeek());
        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_MONTH, dataTransService.getConsumptionCoolingMonth());

        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_DAY, dataTransService.getConsumptionHeatingDay());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_WEEK, dataTransService.getConsumptionHeatingWeek());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_MONTH, dataTransService.getConsumptionHeatingMonth());

        // calculate current day and year energy consumption
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_DAY,
                getCurrentDayConsumption(dataTransService.getConsumptionHeatingWeek()));
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_YEAR,
                getCurrentYearConsumption(dataTransService.getConsumptionHeatingMonth()));
        consumer.accept(CHANNEL_AC_ENERGY_COOLING_CURRENT_DAY,
                getCurrentDayConsumption(dataTransService.getConsumptionCoolingWeek()));
        consumer.accept(CHANNEL_AC_ENERGY_COOLING_CURRENT_YEAR,
                getCurrentYearConsumption(dataTransService.getConsumptionCoolingMonth()));
    }

    private State getPowerOnOff() {
        return TypeHandler.onOffType(dataTransService.getPowerOnOff());
    }

    private State getPowerfulMode() {
        return TypeHandler.onOffType(dataTransService.getPowerfulModeOnOff());
    }

    private State getCurrentOperationMode() {
        return TypeHandler.stringType(dataTransService.getCurrentOperationMode());
    }

    private State getCurrentFanspeed() {
        return TypeHandler.stringType(dataTransService.getCurrentFanspeed());
    }

    private State getCurrentTemperatureSet() {
        return TypeHandler.decimalType(dataTransService.getCurrentTemperatureSet());
    }

    private State getSetpointLeavingWaterTemperature() {
        return TypeHandler.decimalType(dataTransService.getSetpointLeavingWaterTemperature());
    }

    private State getSetpointLeavingWaterOffset() {
        return TypeHandler.decimalType(dataTransService.getSetpointLeavingWaterOffset());
    }

    private State getCurrentTemperatureSetMin() {
        return TypeHandler.decimalType(dataTransService.getCurrentTemperatureSetMin());
    }

    private State getCurrentTemperatureSetMax() {
        return TypeHandler.decimalType(dataTransService.getCurrentTemperatureSetMax());
    }

    private State getCurrentTemperatureSetStep() {
        return TypeHandler.decimalType(dataTransService.getCurrentTemperatureSetStep());
    }

    private State getOutdoorTemperature() {
        return TypeHandler.decimalType(dataTransService.getOutdoorTemperature());
    }

    private State getIndoorTemperature() {
        return TypeHandler.decimalType(dataTransService.getIndoorTemperature());
    }

    private State getLeavingWaterTemperature() {
        return TypeHandler.decimalType(dataTransService.getLeavingWaterTemperature());
    }

    private State getIndoorHumidity() {
        return TypeHandler.decimalType(dataTransService.getIndoorHumidity());
    }

    private State getTimeStamp() {
        return TypeHandler.dateTimeType(dataTransService.getTimeStamp());
    }

    private State getEconoMode() {
        return TypeHandler.onOffType(dataTransService.getEconoMode());
    }

    private State getStreamerMode() {
        return TypeHandler.onOffType(dataTransService.getStreamerMode());
    }

    private State getCurrentFanDirectionHor() {
        return TypeHandler.stringType(dataTransService.getCurrentFanDirectionHor());
    }

    private State getCurrentFanDirectionVer() {
        return TypeHandler.stringType(dataTransService.getCurrentFanDirectionVer());
    }

    private State getCurrentFanDirection() {
        return TypeHandler.stringType(dataTransService.getCurrentFanDirection());
    }

    private State getHolidayMode() {
        return TypeHandler.onOffType(dataTransService.getHolidayMode());
    }
}
