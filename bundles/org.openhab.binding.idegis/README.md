# Idegis Binding

This binding integrates pool controllers of the manufacturer Idegis, for example the Domotic 2, via Modbus.
It reads measurements, status and alarms, switches the outputs (for example the pool pump) and changes the most important settings.

The controllers are modular.
The binding reads which modules are installed and only creates the channels of these modules.

## Supported Things

| Thing        | Description                                                                               |
|--------------|-------------------------------------------------------------------------------------------|
| `controller` | Idegis pool controller with ("Elite Connect") or without electrolysis ("Control Connect") |

The register map comes from version 1.62 of the Modbus table of the manufacturer.
The binding was tested with a Domotic 2 with low salt electrolysis, pH module, temperature and salt measurement.
The channels for ORP, free chlorine and UV follow the table and have not been tested with a device.

The things need the Modbus binding, which is installed automatically.

## Connection

Connect the RS485 port of the controller to an RS485 adapter of the openHAB server or to a Modbus gateway.
The controller is a child of a Modbus bridge:

- `modbus:serial` for an RS485 adapter
- `modbus:tcp` for a gateway. Set `rtuEncoded` to `true` if the gateway passes on RTU telegrams.

The communication settings of the controller and the bridge must match.
The factory settings are 9600 baud, 8 data bits, even parity, 1 stop bit and the Modbus address 2.
The address is the parameter `id` of the bridge.

## Discovery

The binding does not discover controllers.

## Thing Configuration

| Name          | Type    | Description                                                                                | Default | Required | Advanced |
|---------------|---------|--------------------------------------------------------------------------------------------|---------|----------|----------|
| `refresh`     | integer | Poll interval for measurements, status, alarms and outputs in seconds, at least 10         | 30      | no       | yes      |
| `slowRefresh` | integer | Poll interval for settings, clock and the detection of the modules in seconds, at least 10 | 300     | no       | yes      |
| `maxTries`    | integer | Maximum number of tries per Modbus request                                                 | 3       | no       | yes      |

The weekly programs of the controller and the daily counters depend on its clock.
The clock can only be set at the controller: it accepts a new time via Modbus but returns to its own time after a few seconds.

## Properties

| Property              | Description                                                               |
|-----------------------|---------------------------------------------------------------------------|
| `lowSaltCapable`      | Whether the electrolysis can work with low salt concentration (LS models) |
| `nominalProduction`   | Nominal chlorine production of the electrolysis                           |
| `technologies`        | Bits of the modules the controller has (register 0x06)                    |
| `technologiesEnabled` | Bits of the modules enabled in the controller (register 0x0D)             |

Vendor, serial number, product code, hardware version and firmware version are available as well.

## Channels

Channels marked with ¹ are advanced, channels with the access RW can be changed.
A module that is added later is detected without removing the thing.
A module that is switched off in the menu of the controller keeps its channels, except the UV lamp.

### Status (`status`)

Always available.

| Channel            | Type     | R/W | Description                                                                    |
|--------------------|----------|-----|--------------------------------------------------------------------------------|
| `alarm`            | Switch   | R   | At least one alarm is active. Without water flow this includes the flow alarm. |
| `treatment-halted` | Switch   | R   | The water treatment is halted, e.g. without water flow or while calibrating.   |
| `clock` ¹          | DateTime | R   | Date and time of the controller. It can only be set at the controller.         |

### Water Flow (`flow`)

Always available.

| Channel          | Type   | R/W | Description                                                                |
|------------------|--------|-----|----------------------------------------------------------------------------|
| `alarm`          | Switch | R   | No water flow is detected (bubble or switch alarm).                        |
| `bubble-alarm` ¹ | Switch | R   | The internal sensor of the electrolysis cell detects air instead of water. |
| `switch-alarm` ¹ | Switch | R   | The external flow switch reports no water flow.                            |

### Electrolysis (`electrolysis`)

Requires the electrolysis.

| Channel                   | Type                     | R/W | Description                                                                                              |
|---------------------------|--------------------------|-----|----------------------------------------------------------------------------------------------------------|
| `running`                 | Switch                   | R   | The electrolysis produces chlorine.                                                                      |
| `low-salt`                | Switch                   | R   | The electrolysis works in low salt mode. Undefined while the electrolysis is disabled in the controller. |
| `setpoint`                | Number:Dimensionless     | RW  | Production setpoint while the cover is open. Range 0 to 100 %.                                           |
| `cover-setpoint` ¹        | Number:Dimensionless     | RW  | Production setpoint while the cover is closed. Range 0 to 100 %.                                         |
| `active-setpoint` ¹       | Number:Dimensionless     | R   | Setpoint applied at the moment, depending on the cover.                                                  |
| `production`              | Number:Dimensionless     | R   | Current production.                                                                                      |
| `current`                 | Number:ElectricCurrent   | R   | Current through the electrodes.                                                                          |
| `voltage`                 | Number:ElectricPotential | R   | Voltage at the electrodes.                                                                               |
| `production-rate`         | Number                   | R   | Current chlorine production in grams per hour.                                                           |
| `chlorine-today`          | Number:Mass              | R   | Chlorine produced since midnight, according to the clock of the controller.                              |
| `chlorine-this-hour` ¹    | Number:Mass              | R   | Chlorine produced since the start of the hour.                                                           |
| `runtime-today`           | Number:Time              | R   | Runtime of the electrolysis since midnight, according to the clock of the controller.                    |
| `total-hours` ¹           | Number:Time              | R   | Operating hours of the electrolysis.                                                                     |
| `partial-hours` ¹         | Number:Time              | R   | Operating hours of the electrolysis since the last reset of this counter.                                |
| `polarity-reversed` ¹     | Switch                   | R   | The polarity of the electrodes is reversed (cell cleaning).                                              |
| `cover-closed` ¹          | Switch                   | R   | The contact of the cover input is closed.                                                                |
| `cover-setpoint-active` ¹ | Switch                   | R   | The pool is covered and the setpoint for the closed cover applies.                                       |
| `limit-reached` ¹         | Switch                   | R   | The daily production limit is reached.                                                                   |
| `check-cell`              | Switch                   | R   | The electrolysis cell has to be checked.                                                                 |
| `low-conductivity`        | Switch                   | R   | The setpoint is not reached because the conductivity (salt concentration) is too low.                    |
| `high-conductivity`       | Switch                   | R   | The setpoint is not reached because the conductivity (salt concentration) is too high.                   |

### pH (`ph`)

Requires the pH module.

| Channel           | Type        | R/W | Description                                                                                 |
|-------------------|-------------|-----|---------------------------------------------------------------------------------------------|
| `value`           | Number      | R   | Undefined while the controller reports the measurement as unreliable.                       |
| `setpoint`        | Number      | RW  | Setpoint of the dosing pump. Range 7.00 to 7.80.                                            |
| `dosing`          | Switch      | R   | The pH dosing is active.                                                                    |
| `reset-pump-stop` | Switch      | RW  | ON restarts the dosing after a pump stop. The channel returns to OFF by itself.             |
| `pump-hours` ¹    | Number:Time | R   | Operating hours of the dosing pump.                                                         |
| `low-alarm`       | Switch      | R   | The pH is below the alarm limit of the controller.                                          |
| `high-alarm`      | Switch      | R   | The pH is above the alarm limit of the controller.                                          |
| `tank-alarm`      | Switch      | R   | The canister is empty (requires a level sensor).                                            |
| `pump-stop`       | Switch      | R   | The dosing was stopped because the setpoint was not reached within the maximum dosing time. |
| `blown-fuse`      | Switch      | R   | The fuse of the dosing pump is blown.                                                       |
| `check-pump`      | Switch      | R   | The dosing pump is due for maintenance.                                                     |

### Chlorine (`chlorine`)

The channels for ORP and free chlorine (PPM) require the respective module, the others one of them.

| Channel                | Type                     | R/W | Description                                                                                                                    |
|------------------------|--------------------------|-----|--------------------------------------------------------------------------------------------------------------------------------|
| `orp`                  | Number:ElectricPotential | R   | Redox potential. Undefined while the controller reports the measurement as unreliable.                                         |
| `orp-setpoint`         | Number:ElectricPotential | RW  | Setpoint of the redox potential. Range 600 to 850 mV.                                                                          |
| `ppm`                  | Number:Dimensionless     | R   | Chlorine concentration. Undefined while the controller reports the measurement as unreliable.                                  |
| `ppm-setpoint`         | Number:Dimensionless     | RW  | Setpoint of the chlorine concentration. Range 0.25 to 3.00 ppm.                                                                |
| `low-orp-alarm`        | Switch                   | R   | The redox potential is below the alarm limit of the controller.                                                                |
| `high-orp-alarm`       | Switch                   | R   | The redox potential is above the alarm limit of the controller.                                                                |
| `low-ppm-alarm`        | Switch                   | R   | The chlorine concentration is below the alarm limit of the controller.                                                         |
| `high-ppm-alarm`       | Switch                   | R   | The chlorine concentration is above the alarm limit of the controller.                                                         |
| `low-probe-current` ¹  | Switch                   | R   | The current of the chlorine probe is too low.                                                                                  |
| `high-probe-current` ¹ | Switch                   | R   | The current of the chlorine probe is too high.                                                                                 |
| `tank-alarm`           | Switch                   | R   | The canister is empty (only models without electrolysis).                                                                      |
| `pump-stop`            | Switch                   | R   | The dosing was stopped because the setpoint was not reached within the maximum dosing time (only models without electrolysis). |
| `blown-fuse`           | Switch                   | R   | The fuse of the dosing pump is blown.                                                                                          |
| `check-pump`           | Switch                   | R   | The dosing pump is due for maintenance (only models without electrolysis).                                                     |

### Temperature (`temperature`)

Requires the temperature measurement.

| Channel            | Type               | R/W | Description                                                                                         |
|--------------------|--------------------|-----|-----------------------------------------------------------------------------------------------------|
| `value`            | Number:Temperature | R   | Temperature at the sensor. Without water flow this is the temperature in the pipe, not in the pool. |
| `low-threshold` ¹  | Number:Temperature | RW  | Alarm threshold for low temperature. Range 0.0 to 50.0 °C.                                          |
| `high-threshold` ¹ | Number:Temperature | RW  | Alarm threshold for high temperature. Range 0.0 to 50.0 °C.                                         |
| `low-alarm`        | Switch             | R   | The temperature is below the threshold.                                                             |
| `high-alarm`       | Switch             | R   | The temperature is above the threshold.                                                             |

### Salt (`salt`)

Requires the salt measurement.

| Channel            | Type           | R/W | Description                                                                                                                               |
|--------------------|----------------|-----|-------------------------------------------------------------------------------------------------------------------------------------------|
| `value`            | Number:Density | R   | 1 kg/m³ is 1 g/l. Undefined while the controller cannot measure, i.e. without electrolysis current and shortly when the polarity changes. |
| `low-threshold` ¹  | Number:Density | RW  | Alarm threshold for low salt concentration. Range 0.00 to 50.00 kg/m³.                                                                    |
| `high-threshold` ¹ | Number:Density | RW  | Alarm threshold for high salt concentration. Range 0.00 to 50.00 kg/m³.                                                                   |
| `low-alarm`        | Switch         | R   | The salt concentration is below the threshold.                                                                                            |
| `high-alarm`       | Switch         | R   | The salt concentration is above the threshold.                                                                                            |

### UV Lamp (`uv`)

Requires an enabled UV lamp.

| Channel            | Type        | R/W | Description                               |
|--------------------|-------------|-----|-------------------------------------------|
| `lamp`             | Switch      | R   | The UV lamp is on.                        |
| `lamp-hours`       | Number:Time | R   | Operating hours of the current lamp.      |
| `lamp-ignitions` ¹ | Number      | R   | Number of ignitions of the current lamp.  |
| `ballast-alarm`    | Switch      | R   | The ballast of the lamp reports an error. |
| `blown-fuse`       | Switch      | R   | The fuse of the lamp is blown.            |

### Outputs

Always available, one group per output: `output1` to `output4`.

| Channel | Type   | R/W | Description                                                                 |
|---------|--------|-----|-----------------------------------------------------------------------------|
| `mode`  | String | RW  | `OFF`, `ON` or `AUTO` (controlled by the weekly program of the controller). |
| `state` | Switch | R   | Actual state of the relay, also in automatic mode.                          |

### Digital Inputs (`inputs`)

Always available.

| Channel    | Type    | R/W | Description               |
|------------|---------|-----|---------------------------|
| `input1` ¹ | Contact | R   | State of digital input 1. |
| `input2` ¹ | Contact | R   | State of digital input 2. |
| `input3` ¹ | Contact | R   | State of digital input 3. |
| `input4` ¹ | Contact | R   | State of digital input 4. |

## Measurements Without Water Flow

The sensors only deliver values of the pool while the pump is running.
Without water flow, the temperature and the pH drift away because the sensors measure the water in the pipe.
The binding sets a measurement to `UNDEF` when the controller itself reports it as unreliable, but the controller does not do this for the temperature.
Rules that depend on the temperature or the pH should therefore wait a few minutes after the start of the pump.

The salt concentration is calculated from the current of the electrolysis.
It is `UNDEF` without electrolysis and for about a minute when the polarity changes.

## Writing Settings

The controller keeps most settings in its non-volatile memory, which only allows a limited number of writes.
The binding does not write a value that is already set.
Rules should nevertheless change setpoints only when necessary.

Commands are discarded while the controller is not connected.

The ranges of the pH, ORP and chlorine setpoints are the control ranges specified by the manufacturer, not a recommendation for the water quality.
At the lower end, the chlorine may not disinfect reliably.
For example, the CDC (USA) recommends at least 1 ppm free chlorine for home pools, or 2 ppm with cyanuric acid, at a pH of 7.0 to 7.8.
German public pools must reach at least 750 mV at a pH of up to 7.3 in fresh water, and 770 mV at a pH above 7.3 up to 7.5.

## Full Example

### Thing Configuration

```java
Bridge modbus:serial:pool "Modbus Pool" [ port="/dev/ttyUSB0", id=2, baud=9600, dataBits=8, parity="even", stopBits="1.0", encoding="rtu" ]

Thing idegis:controller:pool "Pool Controller" (modbus:serial:pool)
```

### Item Configuration

```java
Number:Temperature   Pool_Temperature   "Water Temperature [%.1f °C]"     { channel="idegis:controller:pool:temperature#value" }
Number               Pool_pH            "pH [%.2f]"                       { channel="idegis:controller:pool:ph#value" }
Number:Density       Pool_Salt          "Salt [%.2f kg/m³]"               { channel="idegis:controller:pool:salt#value" }
Number:Dimensionless Pool_Setpoint      "Production Setpoint [%d %%]"     { channel="idegis:controller:pool:electrolysis#setpoint", unit="%" }
Switch               Pool_Alarm         "Alarm"                           { channel="idegis:controller:pool:status#alarm" }
String               Pool_Pump_Mode     "Pump Mode [%s]"                  { channel="idegis:controller:pool:output1#mode" }
Switch               Pool_Pump          "Pump Running"                    { channel="idegis:controller:pool:output1#state" }
Switch               Pool_pH_Reset      "Reset pH Pump Stop"              { channel="idegis:controller:pool:ph#reset-pump-stop" }
```

### Sitemap Configuration

```perl
sitemap pool label="Pool" {
    Frame {
        Text item=Pool_Temperature
        Text item=Pool_pH
        Setpoint item=Pool_Setpoint minValue=0 maxValue=100 step=10
        Switch item=Pool_Pump_Mode mappings=[OFF="Off", ON="On", AUTO="Automatic"]
    }
}
```
