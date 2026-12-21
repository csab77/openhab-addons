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
package org.openhab.binding.benqprojector.internal.handler;

import static org.openhab.binding.benqprojector.internal.BenqProjectorBindingConstants.*;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.binding.benqprojector.internal.BenqProjectorCommandException;
import org.openhab.binding.benqprojector.internal.BenqProjectorDevice;
import org.openhab.binding.benqprojector.internal.BenqProjectorException;
import org.openhab.binding.benqprojector.internal.configuration.BenqProjectorConfiguration;
import org.openhab.core.i18n.ConfigurationException;
import org.openhab.core.io.transport.serial.SerialPortManager;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.binding.PollingThingHandler;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link BenqProjectorHandler} is responsible for handling commands, which are
 * sent to one of the channels.
 *
 * Based on 'epsonprojector' originally by Pauli Anttila and Yannick Schaus
 *
 * @author Michael Lobstein - Initial contribution
 * @author Christian Schreiner - Use PollingThingHandler
 */
@NonNullByDefault
public class BenqProjectorHandler extends PollingThingHandler<Map<String, State>> {
    private static final int DEFAULT_POLLING_INTERVAL_SEC = 10;

    private final Logger logger = LoggerFactory.getLogger(BenqProjectorHandler.class);
    private final SerialPortManager serialPortManager;
    private final Object sequenceLock = new Object();

    private Optional<BenqProjectorDevice> device = Optional.empty();

    private boolean isPowerOn = false;
    private int pollingInterval = DEFAULT_POLLING_INTERVAL_SEC;

    public BenqProjectorHandler(Thing thing, SerialPortManager serialPortManager) {
        super(thing);
        this.serialPortManager = serialPortManager;
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            pollNow();
        } else {
            synchronized (sequenceLock) {
                sendDataToDevice(channelUID.getId(), command);
            }
        }
    }

    @Override
    protected void initializePolling() throws ConfigurationException {
        final BenqProjectorConfiguration config = getConfigAs(BenqProjectorConfiguration.class);

        if (THING_TYPE_PROJECTOR_SERIAL.equals(thing.getThingTypeUID())) {
            device = Optional.of(new BenqProjectorDevice(serialPortManager, config));
        } else if (THING_TYPE_PROJECTOR_TCP.equals(thing.getThingTypeUID())) {
            device = Optional.of(new BenqProjectorDevice(config));
        } else {
            throw new ConfigurationException("Unsupported thing type " + thing.getThingTypeUID());
        }

        pollingInterval = config.pollingInterval;
    }

    @Override
    protected Duration getRefreshInterval() {
        return Duration.ofSeconds((pollingInterval > 0) ? pollingInterval : DEFAULT_POLLING_INTERVAL_SEC);
    }

    @Override
    protected void disposePolling() {
        closeConnection();
    }

    @Override
    protected Map<String, State> poll() throws IOException {
        synchronized (sequenceLock) {
            Map<String, State> states = new LinkedHashMap<>();
            try {
                for (Channel channel : this.thing.getChannels()) {
                    String channelId = channel.getUID().getId();
                    // only query power when projector is off
                    boolean isPowerChannel = CHANNEL_TYPE_POWER.equals(channelId);
                    if ((isPowerOn || isPowerChannel) && (isPowerChannel || isLinked(channel.getUID()))) {
                        states.put(channelId, queryDataFromDevice(channelId));
                    }
                }
            } catch (BenqProjectorException e) {
                throw new IOException(e.getMessage(), e);
            }
            return states;
        }
    }

    @Override
    protected void onPollFailed(Exception cause) {
        synchronized (sequenceLock) {
            closeConnection();
        }
    }

    @Override
    protected void updateChannels(Map<String, State> states) {
        states.forEach((channelId, state) -> {
            if (isLinked(channelId)) {
                updateState(channelId, state);
            }
        });
    }

    private State queryDataFromDevice(String commandType) throws BenqProjectorException {
        final BenqProjectorDevice remoteController = device.get();

        try {
            if (!remoteController.isConnected()) {
                remoteController.connect();
            }

            switch (commandType) {
                case CHANNEL_TYPE_POWER:
                    final OnOffType powerState = remoteController.getPower();
                    isPowerOn = powerState == OnOffType.ON;
                    return powerState;
                case CHANNEL_TYPE_SOURCE:
                    return new StringType(remoteController.getSource());
                case CHANNEL_TYPE_PICTUREMODE:
                    return new StringType(remoteController.getPictureMode());
                case CHANNEL_TYPE_ASPECTRATIO:
                    return new StringType(remoteController.getAspectRatio());
                case CHANNEL_TYPE_FREEZE:
                    return remoteController.getFreeze();
                case CHANNEL_TYPE_BLANK:
                    return remoteController.getBlank();
                case CHANNEL_TYPE_DIRECTCMD:
                    break;
                case CHANNEL_TYPE_LAMPTIME:
                    return new DecimalType(remoteController.getLampTime());
                default:
                    logger.warn("Unknown '{}' command!", commandType);
                    return UnDefType.UNDEF;
            }
        } catch (BenqProjectorCommandException e) {
            logger.debug("Error executing command '{}', {}", commandType, e.getMessage());
            return UnDefType.UNDEF;
        }

        return UnDefType.UNDEF;
    }

    private void sendDataToDevice(String commandType, Command command) {
        final BenqProjectorDevice remoteController = device.get();

        try {
            if (!remoteController.isConnected()) {
                remoteController.connect();
            }

            switch (commandType) {
                case CHANNEL_TYPE_POWER:
                    remoteController.setPower((OnOffType) command);
                    isPowerOn = (OnOffType) command == OnOffType.ON;

                    // Set Freeze and Blank states to Off when power switched Off
                    if ((OnOffType) command == OnOffType.OFF) {
                        if (isLinked(CHANNEL_TYPE_FREEZE)) {
                            updateState(CHANNEL_TYPE_FREEZE, OnOffType.OFF);
                        }
                        if (isLinked(CHANNEL_TYPE_BLANK)) {
                            updateState(CHANNEL_TYPE_BLANK, OnOffType.OFF);
                        }
                    }
                    break;
                case CHANNEL_TYPE_SOURCE:
                    remoteController.setSource(command.toString());
                    break;
                case CHANNEL_TYPE_PICTUREMODE:
                    remoteController.setPictureMode(command.toString());
                    break;
                case CHANNEL_TYPE_ASPECTRATIO:
                    remoteController.setAspectRatio(command.toString());
                    break;
                case CHANNEL_TYPE_FREEZE:
                    remoteController.setFreeze((OnOffType) command);
                    break;
                case CHANNEL_TYPE_BLANK:
                    remoteController.setBlank((OnOffType) command);
                    break;
                case CHANNEL_TYPE_DIRECTCMD:
                    remoteController.sendDirectCommand(command.toString());
                    break;
                default:
                    logger.warn("Unknown channel: '{}'!", commandType);
                    break;
            }
        } catch (BenqProjectorCommandException | ClassCastException e) {
            logger.debug("Error executing command '{}', {}", commandType, e.getMessage());
        } catch (BenqProjectorException e) {
            logger.warn("Couldn't execute command '{}', {}", commandType, e.getMessage());
            closeConnection();
            // let the next poll reconnect and report the status
            pollNow();
        }
    }

    private void closeConnection() {
        if (device.isPresent()) {
            try {
                logger.debug("Closing connection to device '{}'", this.thing.getUID());
                device.get().disconnect();
            } catch (BenqProjectorException e) {
                logger.debug("Error occurred when closing connection to device '{}'", this.thing.getUID(), e);
            }
        }
    }
}
