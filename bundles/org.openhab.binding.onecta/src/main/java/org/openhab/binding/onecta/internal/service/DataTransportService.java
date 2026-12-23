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
package org.openhab.binding.onecta.internal.service;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.function.Supplier;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.onecta.internal.api.Enums;
import org.openhab.binding.onecta.internal.api.OnectaConnectionClient;
import org.openhab.binding.onecta.internal.api.dto.units.*;
import org.openhab.binding.onecta.internal.exception.DaikinCommunicationException;

/**
 *
 * This class is responsible for storing and interpreting the per-unit data obtained from the OnectaConnectionClient.
 * 
 * @author Alexander Drent - Initial contribution
 *
 */
@NonNullByDefault
public class DataTransportService {

    private final String unitId;
    private final Enums.ManagementPoint managementPointType;
    // replaced by the polling, while commands read it in other threads
    private volatile @Nullable Unit unit;
    private final Supplier<@Nullable OnectaConnectionClient> connectionClientSupplier;

    public DataTransportService(String unitId, Enums.ManagementPoint managementPointType,
            Supplier<@Nullable OnectaConnectionClient> connectionClientSupplier) {
        this.unitId = unitId;
        this.managementPointType = managementPointType;
        this.connectionClientSupplier = connectionClientSupplier;
    }

    private OnectaConnectionClient getConnectionClient() {
        OnectaConnectionClient connectionClient = connectionClientSupplier.get();
        if (connectionClient == null) {
            throw new IllegalStateException("The Onecta account is not available");
        }
        return connectionClient;
    }

    public void refreshUnit() {
        OnectaConnectionClient connectionClient = connectionClientSupplier.get();
        this.unit = connectionClient == null ? null : connectionClient.getUnit(unitId);
    }

    public boolean isAvailable() {
        return getManagementPoint(managementPointType) != null;
    }

    public Enums.ManagementPoint getManagementPointType() {
        return managementPointType;
    }

    private @Nullable ManagementPoint getManagementPoint(Enums.ManagementPoint managementPoint) {
        Unit unit = this.unit;
        return unit == null ? null : unit.findManagementPointsByType(managementPoint.getValue());
    }

    /**
     * @throws IllegalStateException if there is no data of the unit yet
     */
    public String getEmbeddedId() {
        ManagementPoint managementPoint = getManagementPoint(managementPointType);
        if (managementPoint == null) {
            throw new IllegalStateException("There is no data of unit " + unitId);
        }
        return managementPoint.getEmbeddedId();
    }

    /**
     * @return the current operation mode, or {@code null} if the management point does not report one
     */
    public Enums.@Nullable OperationMode getCurrentOperationMode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getOperationMode) //
                .map(GatwaySubValueString::getValue) //
                .map(Enums.OperationMode::fromValue) //
                .orElse(null);
    }

    /**
     * Commands address the settings of the current operation mode, so they are impossible without one.
     */
    private Enums.OperationMode requireCurrentOperationMode() {
        Enums.OperationMode operationMode = getCurrentOperationMode();
        if (operationMode == null) {
            throw new IllegalStateException("The operation mode of unit " + unitId + " is unknown");
        }
        return operationMode;
    }

    public Enums.@Nullable SetpointMode getSetpointMode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getSetpointMode) //
                .map(GatwaySubValueString::getValue) //
                .map(Enums.SetpointMode::fromValue) //
                .orElse(null);
    }

    public Enums.@Nullable HeatupMode getHeatupMode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getHeatupMode) //
                .map(GatwaySubValueString::getValue) //
                .map(Enums.HeatupMode::fromValue) //
                .orElse(null);
    }

    public void setCurrentOperationMode(Enums.OperationMode value) throws DaikinCommunicationException {
        getConnectionClient().setCurrentOperationMode(unitId, getEmbeddedId(), value);
    }

    public Enums.FanSpeed getCurrentFanspeed() {
        Optional<AutoFanSpeed> fanSpeed = Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL))
                .map(ManagementPoint::getFanControl).map(FanControl::getValue).map(FanControlValue::getOperationModes)
                .map(om -> om.getFanOperationMode(getCurrentOperationMode())).map(FanOnlyClass::getFanSpeed);
        String fanMode = fanSpeed.map(AutoFanSpeed::getCurrentMode).map(FanCurrentMode::getValue).orElse(null);

        if (fanMode == null) {
            return Enums.FanSpeed.NOTAVAILABLE;
        }
        if (Enums.FanSpeedMode.FIXED.getValue().equals(fanMode)) {
            Integer level = fanSpeed.map(AutoFanSpeed::getModes).map(ActionTypesModes::getFixed)
                    .map(FanSpeedFixed::getValue).orElse(null);
            return level == null ? Enums.FanSpeed.NOTAVAILABLE : Enums.FanSpeed.fromValue(fanMode + "_" + level);
        }
        return Enums.FanSpeed.fromValue(fanMode);
    }

    public void setFanSpeed(Enums.FanSpeed value) throws DaikinCommunicationException {
        getConnectionClient().setFanSpeed(unitId, getEmbeddedId(), requireCurrentOperationMode(), value);
    }

    public Enums.FanMovementHor getCurrentFanDirectionHor() {
        String fanMode = Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL))
                .map(ManagementPoint::getFanControl).map(FanControl::getValue).map(FanControlValue::getOperationModes)
                .map(om -> om.getFanOperationMode(getCurrentOperationMode())).map(FanOnlyClass::getFanDirection)
                .map(FanDirection::getHorizontal).map(FanMovement::getCurrentMode).map(FanCurrentMode::getValue)
                .orElse(null);
        return Enums.FanMovementHor.fromValue(fanMode);
    }

    public Enums.FanMovementVer getCurrentFanDirectionVer() {
        String fanMode = Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL))
                .map(ManagementPoint::getFanControl).map(FanControl::getValue).map(FanControlValue::getOperationModes)
                .map(om -> om.getFanOperationMode(getCurrentOperationMode())).map(FanOnlyClass::getFanDirection)
                .map(FanDirection::getVertical).map(FanMovement::getCurrentMode).map(FanCurrentMode::getValue)
                .orElse(null);
        return Enums.FanMovementVer.fromValue(fanMode);
    }

    public Enums.@Nullable FanMovement getCurrentFanDirection() {
        String setting = String.format("%s_%s", getCurrentFanDirectionHor().toString(),
                getCurrentFanDirectionVer().toString());
        return switch (setting) {
            case "STOPPED_STOPPED", "NOTAVAILABLE_STOPPED" -> Enums.FanMovement.STOPPED;
            case "SWING_STOPPED" -> Enums.FanMovement.HORIZONTAL;
            case "STOPPED_SWING", "NOTAVAILABLE_SWING" -> Enums.FanMovement.VERTICAL;
            case "SWING_SWING" -> Enums.FanMovement.VERTICAL_AND_HORIZONTAL;
            case "STOPPED_WINDNICE", "NOTAVAILABLE_WINDNICE" -> Enums.FanMovement.VERTICAL_EXTRA;
            case "SWING_WINDNICE" -> Enums.FanMovement.VERTICAL_AND_HORIZONTAL_EXTRA;
            // e.g. heat pumps, which have no fan control
            default -> null;
        };
    }

    public void setCurrentFanDirection(Enums.FanMovement value) throws DaikinCommunicationException {
        getConnectionClient().setCurrentFanDirection(unitId, getEmbeddedId(), requireCurrentOperationMode(), value);
    }

    public void setCurrentFanDirectionHor(Enums.FanMovementHor value) throws DaikinCommunicationException {
        getConnectionClient().setCurrentFanDirectionHor(unitId, getEmbeddedId(), requireCurrentOperationMode(), value);
    }

    public void setCurrentFanDirectionVer(Enums.FanMovementVer value) throws DaikinCommunicationException {
        getConnectionClient().setCurrentFanDirectionVer(unitId, getEmbeddedId(), requireCurrentOperationMode(), value);
    }

    public @Nullable String getPowerOnOff() {
        return Optional.ofNullable(getManagementPoint(managementPointType)) // .
                .map(ManagementPoint::getOnOffMode) // .
                .map(GatwaySubValueString::getValue) // .
                .orElse(null);
    }

    public @Nullable String getPowerfulModeOnOff() {
        return Optional.ofNullable(getManagementPoint(managementPointType)) //
                .map(ManagementPoint::getPowerfulMode) //
                .map(GatwaySubValueString::getValue) //
                .orElse(null);
    }

    public void setPowerOnOff(Enums.OnOff value) throws DaikinCommunicationException {
        getConnectionClient().setPowerOnOff(unitId, getEmbeddedId(), value);
    }

    public void setPowerfulModeOnOff(Enums.OnOff value) throws DaikinCommunicationException {
        getConnectionClient().setPowerfulModeOnOff(unitId, getEmbeddedId(), value);
    }

    public @Nullable String getEconoMode() {
        return Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL)) //
                .map(ManagementPoint::getEconoMode) //
                .map(GatwaySubValueString::getValue) //
                .orElse(null);
    }

    public void setEconoMode(Enums.OnOff value) throws DaikinCommunicationException {
        getConnectionClient().setEconoMode(unitId, getEmbeddedId(), value);
    }

    public @Nullable String getUnitName() {
        return Optional.ofNullable(getManagementPoint(managementPointType)) //
                .map(ManagementPoint::getNameValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTemperatureSet() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getTemperatureControl) //
                .map(TemperatureControl::getValue) //
                .map(TemperatureControlValue::getOperationModes) //
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints) //
                .map(Setpoints::getRoomTemperature) //
                .map(IconID::getValue) //
                .orElse(null);
    }

    public void setCurrentTemperatureSet(float value) throws DaikinCommunicationException {
        Number max = getCurrentTemperatureSetMax();
        if (max == null || value <= max.floatValue()) {
            getConnectionClient().setCurrentTemperatureRoomSet(unitId, getEmbeddedId(), requireCurrentOperationMode(),
                    value);
        }
    }

    public @Nullable Number getCurrentTemperatureSetMin() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getTemperatureControl) //
                .map(TemperatureControl::getValue) //
                .map(TemperatureControlValue::getOperationModes) //
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints) //
                .map(Setpoints::getRoomTemperature) //
                .map(IconID::getMinValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTemperatureSetMax() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getTemperatureControl) //
                .map(TemperatureControl::getValue) //
                .map(TemperatureControlValue::getOperationModes) //
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints) //
                .map(Setpoints::getRoomTemperature) //
                .map(IconID::getMaxValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTemperatureSetStep() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getTemperatureControl) //
                .map(TemperatureControl::getValue) //
                .map(TemperatureControlValue::getOperationModes) //
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints) //
                .map(Setpoints::getRoomTemperature) //
                .map(IconID::getStepValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTankTemperatureSet() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)) //
                .map(ManagementPoint::getTemperatureControl) //
                .map(TemperatureControl::getValue) //
                .map(TemperatureControlValue::getOperationModes) //
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints) //
                .map(Setpoints::getdomesticHotWaterTemperature)//
                .map(IconID::getValue) //
                .orElse(null);
    }

    public void setCurrentTankTemperatureSet(float value) throws DaikinCommunicationException {
        Number max = getCurrentTankTemperatureSetMax();
        if (max == null || value <= max.floatValue()) {
            getConnectionClient().setCurrentTemperatureHotWaterSet(unitId, getEmbeddedId(),
                    requireCurrentOperationMode(), value);
        }
    }

    public @Nullable Number getCurrentTankTemperatureSetMin() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getTemperatureControl)//
                .map(TemperatureControl::getValue)//
                .map(TemperatureControlValue::getOperationModes)//
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints)//
                .map(Setpoints::getdomesticHotWaterTemperature)//
                .map(IconID::getMinValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTankTemperatureSetMax() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getTemperatureControl)//
                .map(TemperatureControl::getValue)//
                .map(TemperatureControlValue::getOperationModes)//
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints)//
                .map(Setpoints::getdomesticHotWaterTemperature)//
                .map(IconID::getMaxValue) //
                .orElse(null);
    }

    public @Nullable Number getCurrentTankTemperatureSetStep() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getTemperatureControl)//
                .map(TemperatureControl::getValue)//
                .map(TemperatureControlValue::getOperationModes)//
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints)//
                .map(Setpoints::getdomesticHotWaterTemperature)//
                .map(IconID::getStepValue) //
                .orElse(null);
    }

    public @Nullable Number getSetpointLeavingWaterTemperature() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getTemperatureControl)//
                .map(TemperatureControl::getValue)//
                .map(TemperatureControlValue::getOperationModes)//
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints)//
                .map(Setpoints::getLeavingWaterTemperature)//
                .map(IconID::getValue) //
                .orElse(null);
    }

    public void setSetpointLeavingWaterTemperature(float value) throws DaikinCommunicationException {
        getConnectionClient().setSetpointLeavingWaterTemperature(unitId, getEmbeddedId(), requireCurrentOperationMode(),
                value);
    }

    public @Nullable Number getSetpointLeavingWaterOffset() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getTemperatureControl)//
                .map(TemperatureControl::getValue)//
                .map(TemperatureControlValue::getOperationModes)//
                .map(modes -> modes.getOperationMode(getCurrentOperationMode())) //
                .map(OpertationMode::getSetpoints)//
                .map(Setpoints::getLeavingWaterOffset)//
                .map(IconID::getValue) //
                .orElse(null);
    }

    public void setSetpointLeavingWaterOffset(float value) throws DaikinCommunicationException {
        getConnectionClient().setSetpointLeavingWaterOffset(unitId, getEmbeddedId(), requireCurrentOperationMode(),
                value);
    }

    public @Nullable Number getIndoorTemperature() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getSensoryData)//
                .map(SensoryData::getValue)//
                .map(SensoryDataValue::getRoomTemperature)//
                .map(IconID::getValue).orElse(null);
    }

    public @Nullable Number getLeavingWaterTemperature() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getSensoryData)//
                .map(SensoryData::getValue)//
                .map(SensoryDataValue::getLeavingWaterTemperature)//
                .map(IconID::getValue).orElse(null);
    }

    public @Nullable Number getTankTemperature() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getSensoryData)//
                .map(SensoryData::getValue)//
                .map(SensoryDataValue::getTankTemperature)//
                .map(IconID::getValue).orElse(null);
    }

    public @Nullable Number getIndoorHumidity() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getSensoryData)//
                .map(SensoryData::getValue)//
                .map(SensoryDataValue::getRoomHumidity)//
                .map(IconID::getValue).orElse(null);
    }

    public @Nullable ZonedDateTime getTimeStamp() {
        return Optional.ofNullable(unit).map(Unit::getTimestamp).map(ZonedDateTime::parse).orElse(null);
    }

    public @Nullable Number getOutdoorTemperature() {
        return Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL))//
                .map(ManagementPoint::getSensoryData)//
                .map(SensoryData::getValue)//
                .map(SensoryDataValue::getOutdoorTemperature)//
                .map(IconID::getValue)//
                .orElse(null);
    }

    public @Nullable String getStreamerMode() {
        return Optional.ofNullable(getManagementPoint(Enums.ManagementPoint.CLIMATECONTROL))//
                .map(ManagementPoint::getStreamerMode)//
                .map(GatwaySubValueString::getValue)//
                .orElse(null);
    }

    public void setStreamerMode(Enums.OnOff value) throws DaikinCommunicationException {
        getConnectionClient().setStreamerMode(unitId, getEmbeddedId(), value);
    }

    public @Nullable String getHolidayMode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getHolidayMode)//
                .map(HolidayMode::getValue)//
                .orElse(null);
    }

    public @Nullable Boolean getIsHolidayModeActive() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getisHolidayModeActive)//
                .map(GatwaySubValueBoolean::getValue)//
                .orElse(null);
    }

    public @Nullable Boolean getIsPowerfulModeActive() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getisHolidayModeActive)//
                .map(GatwaySubValueBoolean::getValue)//
                .orElse(null);
    }

    public void setHolidayMode(Enums.OnOff value) throws DaikinCommunicationException {
        getConnectionClient().setHolidayMode(unitId, getEmbeddedId(), value);
    }

    public Float @Nullable [] getConsumptionCoolingDay() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getCooling)//
                .map(Ing::getDay)//
                .orElse(null);
    }

    public Float @Nullable [] getConsumptionCoolingWeek() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getCooling)//
                .map(Ing::getWeek)//
                .orElse(null);
    }

    public Float @Nullable [] getConsumptionCoolingMonth() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getCooling)//
                .map(Ing::getMonth)//
                .orElse(null);
    }

    public Float @Nullable [] getConsumptionHeatingDay() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getHeating)//
                .map(Ing::getDay)//
                .orElse(null);
    }

    public Float @Nullable [] getConsumptionHeatingWeek() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getHeating)//
                .map(Ing::getWeek)//
                .orElse(null);
    }

    public Float @Nullable [] getConsumptionHeatingMonth() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))//
                .map(ManagementPoint::getConsumptionData)//
                .map(ConsumptionData::getValue)//
                .map(ConsumptionDataValue::getElectrical)//
                .map(Electrical::getHeating)//
                .map(Ing::getMonth)//
                .orElse(null);
    }

    public @Nullable Boolean getDaylightSavingTimeEnabled() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getDaylightSavingTimeEnabled).map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable String getFirmwareVerion() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getFirmwareVersion).map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable Boolean getIsFirmwareUpdateSupported() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getIsFirmwareUpdateSupported).map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable Boolean getIsInErrorState() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getIsInErrorState)
                .map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable String getErrorCode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getErrorCode)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable Boolean getIsInEmergencyState() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getIsInEmergencyState).map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable Boolean getIsInInstallerState() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getIsInInstallerState).map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable Boolean getIsInWarningState() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getIsInWarningState).map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable Boolean getIsLedEnabled() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getIsLedEnabled)
                .map(GatwaySubValueBoolean::getValue).orElse(null);
    }

    public @Nullable String getRegionCode() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getRegionCode)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getSerialNumber() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getSerialNumber)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getSsid() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getSsid)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getTimeZone() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getTimeZone)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getWifiConectionSSid() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getWifiConnectionSSID).map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable Integer getWifiConectionStrength() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType))
                .map(ManagementPoint::getWifiConnectionStrength).map(GatwaySubValueInteger::getValue).orElse(null);
    }

    public @Nullable String getModelInfo() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getModelInfo)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getIpAddress() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getIpAddress)
                .map(GatwaySubValueString::getValue).orElse(null);
    }

    public @Nullable String getMacAddress() {
        return Optional.ofNullable(getManagementPoint(this.managementPointType)).map(ManagementPoint::getMacAddress)
                .map(GatwaySubValueString::getValue).orElse(null);
    }
}
