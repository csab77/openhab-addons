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
import static org.openhab.binding.onecta.internal.type.TypeHandler.*;

import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.binding.onecta.internal.api.Enums;
import org.openhab.binding.onecta.internal.exception.DaikinCommunicationException;
import org.openhab.binding.onecta.internal.service.DataTransportService;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.Thing;
import org.openhab.core.types.Command;
import org.openhab.core.types.State;

/**
 * The {@link OnectaDeviceHandler} is responsible for handling commands, which are
 * sent to one of the channels.
 *
 * @author Alexander Drent - Initial contribution
 */
@NonNullByDefault
public class OnectaDeviceHandler extends AbstractOnectaHandler {

    public OnectaDeviceHandler(Thing thing) {
        super(thing, Enums.ManagementPoint.CLIMATECONTROL);
    }

    @Override
    protected void sendCommand(DataTransportService data, String channelId, Command command)
            throws DaikinCommunicationException {
        switch (channelId) {
            case CHANNEL_AC_POWER -> data.setPowerOnOff(toOnOff(command));
            case CHANNEL_AC_POWERFULMODE -> data.setPowerfulModeOnOff(toOnOff(command));
            case CHANNEL_AC_OPERATIONMODE -> data.setCurrentOperationMode(toEnum(Enums.OperationMode.class, command));
            case CHANNEL_AC_TEMP -> data.setCurrentTemperatureSet(toCelsius(command));
            case CHANNEL_AC_FANSPEED -> data.setFanSpeed(toEnum(Enums.FanSpeed.class, command));
            case CHANNEL_AC_FANMOVEMENT -> data.setCurrentFanDirection(toEnum(Enums.FanMovement.class, command));
            case CHANNEL_AC_FANMOVEMENT_HOR ->
                data.setCurrentFanDirectionHor(toEnum(Enums.FanMovementHor.class, command));
            case CHANNEL_AC_FANMOVEMENT_VER ->
                data.setCurrentFanDirectionVer(toEnum(Enums.FanMovementVer.class, command));
            case CHANNEL_AC_ECONOMODE -> data.setEconoMode(toOnOff(command));
            case CHANNEL_AC_STREAMER -> data.setStreamerMode(toOnOff(command));
            case CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET -> data.setSetpointLeavingWaterOffset(toCelsius(command));
            case CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP -> data.setSetpointLeavingWaterTemperature(toCelsius(command));
            default -> super.sendCommand(data, channelId, command);
        }
    }

    @Override
    protected boolean isOperationModeChanging() {
        return !channelsRefreshDelay.isDelayPassed(CHANNEL_AC_OPERATIONMODE);
    }

    @Override
    protected void readStates(DataTransportService data, BiConsumer<String, State> consumer) {
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_POWER)) {
            consumer.accept(CHANNEL_AC_POWER, onOffType(data.getPowerOnOff()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_POWERFULMODE)) {
            consumer.accept(CHANNEL_AC_POWERFULMODE, onOffType(data.getPowerfulModeOnOff()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_OPERATIONMODE)) {
            consumer.accept(CHANNEL_AC_OPERATIONMODE, stringType(data.getCurrentOperationMode()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_TEMP)) {
            consumer.accept(CHANNEL_AC_TEMP, temperature(data.getCurrentTemperatureSet()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET)) {
            consumer.accept(CHANNEL_AC_SETPOINT_LEAVINGWATER_OFFSET, temperature(data.getSetpointLeavingWaterOffset()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP)) {
            consumer.accept(CHANNEL_AC_SETPOINT_LEAVINGWATER_TEMP,
                    temperature(data.getSetpointLeavingWaterTemperature()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANSPEED)) {
            consumer.accept(CHANNEL_AC_FANSPEED, stringType(data.getCurrentFanspeed()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT, stringType(data.getCurrentFanDirection()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT_HOR)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT_HOR, stringType(data.getCurrentFanDirectionHor()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_FANMOVEMENT_VER)) {
            consumer.accept(CHANNEL_AC_FANMOVEMENT_VER, stringType(data.getCurrentFanDirectionVer()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_ECONOMODE)) {
            consumer.accept(CHANNEL_AC_ECONOMODE, onOffType(data.getEconoMode()));
        }
        if (channelsRefreshDelay.isDelayPassed(CHANNEL_AC_STREAMER)) {
            consumer.accept(CHANNEL_AC_STREAMER, onOffType(data.getStreamerMode()));
        }

        consumer.accept(CHANNEL_AC_TEMPMIN, temperature(data.getCurrentTemperatureSetMin()));
        consumer.accept(CHANNEL_AC_TEMPMAX, temperature(data.getCurrentTemperatureSetMax()));
        consumer.accept(CHANNEL_AC_TEMPSTEP, temperature(data.getCurrentTemperatureSetStep()));
        consumer.accept(CHANNEL_INDOOR_TEMP, temperature(data.getIndoorTemperature()));
        consumer.accept(CHANNEL_OUTDOOR_TEMP, temperature(data.getOutdoorTemperature()));
        consumer.accept(CHANNEL_LEAVINGWATER_TEMP, temperature(data.getLeavingWaterTemperature()));
        consumer.accept(CHANNEL_INDOOR_HUMIDITY, quantityType(data.getIndoorHumidity(), Units.PERCENT));
        consumer.accept(CHANNEL_AC_HOLIDAYMODE, onOffType(data.getHolidayMode()));
        consumer.accept(CHANNEL_AC_TIMESTAMP, dateTimeType(data.getTimeStamp()));

        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_DAY, data.getConsumptionCoolingDay());
        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_WEEK, data.getConsumptionCoolingWeek());
        readConsumption(consumer, CHANNEL_AC_ENERGY_COOLING_MONTH, data.getConsumptionCoolingMonth());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_DAY, data.getConsumptionHeatingDay());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_WEEK, data.getConsumptionHeatingWeek());
        readConsumption(consumer, CHANNEL_AC_ENERGY_HEATING_MONTH, data.getConsumptionHeatingMonth());

        // calculate current day and year energy consumption
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_DAY,
                getCurrentDayConsumption(data.getConsumptionHeatingWeek()));
        consumer.accept(CHANNEL_AC_ENERGY_HEATING_CURRENT_YEAR,
                getCurrentYearConsumption(data.getConsumptionHeatingMonth()));
        consumer.accept(CHANNEL_AC_ENERGY_COOLING_CURRENT_DAY,
                getCurrentDayConsumption(data.getConsumptionCoolingWeek()));
        consumer.accept(CHANNEL_AC_ENERGY_COOLING_CURRENT_YEAR,
                getCurrentYearConsumption(data.getConsumptionCoolingMonth()));
    }
}
