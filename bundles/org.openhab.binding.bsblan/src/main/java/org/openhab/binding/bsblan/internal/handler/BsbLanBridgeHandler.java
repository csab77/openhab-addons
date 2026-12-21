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
package org.openhab.binding.bsblan.internal.handler;

import static org.openhab.binding.bsblan.internal.BsbLanBindingConstants.*;

import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bsblan.internal.api.BsbLanApiCaller;
import org.openhab.binding.bsblan.internal.api.dto.BsbLanApiParameterQueryResponseDTO;
import org.openhab.binding.bsblan.internal.configuration.BsbLanBridgeConfiguration;
import org.openhab.core.i18n.ConfigurationException;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.binding.PollingBridgeHandler;
import org.openhab.core.types.Command;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridge for BSB-LAN devices.
 *
 * @author Peter Schraffl - Initial contribution
 * @author Christian Schreiner - Use PollingBridgeHandler
 */
@NonNullByDefault
public class BsbLanBridgeHandler extends PollingBridgeHandler<BsbLanApiParameterQueryResponseDTO> {

    private final Logger logger = LoggerFactory.getLogger(BsbLanBridgeHandler.class);
    private final Set<BsbLanBaseThingHandler> things = new HashSet<>();
    private BsbLanBridgeConfiguration bridgeConfig = new BsbLanBridgeConfiguration();
    private @Nullable ScheduledFuture<?> debouncedInit;
    private volatile @Nullable BsbLanApiParameterQueryResponseDTO cachedParameterQueryResponse;

    public BsbLanBridgeHandler(Bridge bridge) {
        super(bridge);
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
    }

    public void registerThing(final BsbLanBaseThingHandler parameter) {
        this.things.add(parameter);

        // To avoid having to wait up to refreshInterval seconds until values are updated
        // for the added thing, we trigger a debounced refresh to shorten the delay.
        // Alternatively the thing itself could make an additional REST call
        // on initialization but this would flood the device when lots of parameters are setup.

        // use a local variable to avoid the build warning "Potential null pointer access"
        ScheduledFuture<?> localDebouncedInit = debouncedInit;
        if (localDebouncedInit == null || localDebouncedInit.isCancelled() || localDebouncedInit.isDone()) {
            debouncedInit = scheduler.schedule((Runnable) this::pollNow, 2, TimeUnit.SECONDS);
        }
    }

    @Override
    protected void initializePolling() throws ConfigurationException {
        bridgeConfig = getConfigAs(BsbLanBridgeConfiguration.class);

        if (bridgeConfig.host.isBlank()) {
            throw new ConfigurationException("Parameter 'host' is mandatory and must be configured");
        }
        if (bridgeConfig.refreshInterval < MIN_REFRESH_INTERVAL) {
            throw new ConfigurationException(
                    String.format("Parameter 'refreshInterval' must be at least %d seconds", MIN_REFRESH_INTERVAL));
        }
    }

    @Override
    protected Duration getRefreshInterval() {
        return Duration.ofSeconds(bridgeConfig.refreshInterval);
    }

    @Override
    protected void disposePolling() {
        // use a local variable to avoid the build warning "Potential null pointer access"
        ScheduledFuture<?> localDebouncedInit = debouncedInit;
        if (localDebouncedInit != null) {
            localDebouncedInit.cancel(true);
        }
        things.clear();
    }

    public @Nullable BsbLanApiParameterQueryResponseDTO getCachedParameterQueryResponse() {
        return cachedParameterQueryResponse;
    }

    public BsbLanBridgeConfiguration getBridgeConfiguration() {
        return bridgeConfig;
    }

    @Override
    protected BsbLanApiParameterQueryResponseDTO poll() throws IOException {
        logger.trace("Refreshing parameter values");

        Set<Integer> parameterIds = things.stream() //
                .filter(thing -> thing instanceof BsbLanParameterHandler) //
                .map(thing -> (BsbLanParameterHandler) thing) //
                .map(thing -> thing.getParameterId()) //
                .collect(Collectors.toSet());

        BsbLanApiParameterQueryResponseDTO response = new BsbLanApiCaller(bridgeConfig).queryParameters(parameterIds);
        // InetAddress.isReachable(...) check returned false on RPi although the device is reachable (worked on
        // Windows). Therefore we check status depending on the response.
        if (response == null) {
            cachedParameterQueryResponse = null;
            throw new IOException(
                    "Did not receive a response from BSB-LAN device. Check your configuration and if device is online.");
        }
        return response;
    }

    @Override
    protected void updateChannels(BsbLanApiParameterQueryResponseDTO data) {
        cachedParameterQueryResponse = data;
        for (BsbLanBaseThingHandler parameter : things) {
            parameter.refresh(bridgeConfig);
        }
    }
}
