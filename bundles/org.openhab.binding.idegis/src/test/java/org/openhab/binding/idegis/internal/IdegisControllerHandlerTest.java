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
package org.openhab.binding.idegis.internal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openhab.binding.modbus.handler.ModbusEndpointThingHandler;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.i18n.TimeZoneProvider;
import org.openhab.core.io.transport.modbus.AsyncModbusFailure;
import org.openhab.core.io.transport.modbus.AsyncModbusReadResult;
import org.openhab.core.io.transport.modbus.AsyncModbusWriteResult;
import org.openhab.core.io.transport.modbus.ModbusCommunicationInterface;
import org.openhab.core.io.transport.modbus.ModbusFailureCallback;
import org.openhab.core.io.transport.modbus.ModbusReadCallback;
import org.openhab.core.io.transport.modbus.ModbusReadFunctionCode;
import org.openhab.core.io.transport.modbus.ModbusReadRequestBlueprint;
import org.openhab.core.io.transport.modbus.ModbusRegisterArray;
import org.openhab.core.io.transport.modbus.ModbusWriteCallback;
import org.openhab.core.io.transport.modbus.ModbusWriteRegisterRequestBlueprint;
import org.openhab.core.io.transport.modbus.ModbusWriteRequestBlueprint;
import org.openhab.core.io.transport.modbus.PollTask;
import org.openhab.core.io.transport.modbus.endpoint.ModbusSlaveEndpoint;
import org.openhab.core.io.transport.modbus.endpoint.ModbusTCPSlaveEndpoint;
import org.openhab.core.io.transport.modbus.exception.ModbusSlaveErrorResponseException;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelGroupUID;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.BridgeHandler;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ChannelBuilder;
import org.openhab.core.thing.binding.builder.ThingBuilder;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;

/**
 * Tests for {@link IdegisControllerHandler} against a simulated controller. Its registers contain the values recorded
 * from a Domotic 2 with low salt electrolysis while the pump was running. The registers the recording does not contain
 * (identification except the technologies, reliability of the pH, relay state) are made up from the register table.
 * <p>
 * Modbus callbacks run synchronously unless a test holds them back, scheduled jobs run when the test asks for it.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
@SuppressWarnings("null") // Mockito and parts of the openHAB core API are not designed with null annotations in mind
class IdegisControllerHandlerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final ThingUID BRIDGE_UID = new ThingUID("modbus", "serial", "pool");
    private static final ThingUID THING_UID = new ThingUID(IdegisBindingConstants.THING_TYPE_CONTROLLER, BRIDGE_UID,
            "pool");
    private static final int PH_CONTROL_WORD = 5696;
    private static final int RESET_BIT = 1 << 13;

    private final FakeController controller = new FakeController();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final Map<String, State> states = new HashMap<>();
    private final ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
    private final Bridge bridge = mock(Bridge.class);

    private Thing thing = mock(Thing.class);
    private IdegisControllerHandler handler = mock(IdegisControllerHandler.class);

    private void start() {
        start(Map.of());
    }

    private void start(Map<String, Object> config) {
        ModbusEndpointThingHandler bridgeHandler = mock(ModbusEndpointThingHandler.class,
                withSettings().extraInterfaces(BridgeHandler.class));
        when(bridgeHandler.getCommunicationInterface()).thenReturn(controller);
        try {
            when(bridgeHandler.getSlaveId()).thenReturn(1);
        } catch (org.openhab.binding.modbus.handler.EndpointNotInitializedException e) {
            throw new IllegalStateException(e);
        }
        when(bridge.getUID()).thenReturn(BRIDGE_UID);
        when(bridge.getHandler()).thenReturn((BridgeHandler) bridgeHandler);
        when(bridge.getStatus()).thenReturn(controller.closed ? ThingStatus.OFFLINE : ThingStatus.ONLINE);

        thing = ThingBuilder.create(IdegisBindingConstants.THING_TYPE_CONTROLLER, THING_UID).withBridge(BRIDGE_UID)
                .withConfiguration(new Configuration(config)).build();
        TimeZoneProvider timeZoneProvider = () -> ZONE;
        handler = new IdegisControllerHandler(thing, timeZoneProvider, scheduler.executor);

        when(callback.getBridge(BRIDGE_UID)).thenReturn(bridge);
        when(callback.createChannelBuilders(any(), any())).thenAnswer(inv -> {
            ChannelGroupUID group = inv.getArgument(0);
            List<ChannelBuilder> builders = new ArrayList<>();
            for (IdegisChannel channel : IdegisChannel.values()) {
                if (channel.group().equals(group.getId())) {
                    builders.add(ChannelBuilder.create(new ChannelUID(group, channel.id())));
                }
            }
            return builders;
        });
        doAnswer(inv -> {
            thing.setStatusInfo(inv.getArgument(1));
            return null;
        }).when(callback).statusUpdated(any(), any());
        doAnswer(inv -> {
            thing = inv.getArgument(0);
            return null;
        }).when(callback).thingUpdated(any());
        doAnswer(inv -> {
            states.put(inv.getArgument(0, ChannelUID.class).getId(), inv.getArgument(1));
            return null;
        }).when(callback).stateUpdated(any(), any());
        handler.setCallback(callback);
        handler.initialize();
        scheduler.runPeriodic();
    }

    private void command(String channel, Command command) {
        handler.handleCommand(new ChannelUID(THING_UID, channel), command);
    }

    private Set<String> groups() {
        Set<String> groups = new HashSet<>();
        thing.getChannels().stream().map(Channel::getUID).map(uid -> uid.getId().split("#")[0]).forEach(groups::add);
        return groups;
    }

    private void assertStatus(ThingStatus status, ThingStatusDetail detail) {
        assertEquals(status, thing.getStatus());
        assertEquals(detail, thing.getStatusInfo().getStatusDetail());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Detection

    @Test
    void channelsMatchTheModules() {
        start();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(Set.of("status", "flow", "electrolysis", "ph", "temperature", "salt", "output1", "output2",
                "output3", "output4", "inputs"), groups());
        assertEquals("true", thing.getProperties().get(IdegisBindingConstants.PROPERTY_LOW_SALT_CAPABLE));
        assertEquals("0x9A73", thing.getProperties().get(IdegisBindingConstants.PROPERTY_TECHNOLOGIES));
        assertEquals("Idegis", thing.getProperties().get(Thing.PROPERTY_VENDOR));
        assertEquals(OnOffType.ON, states.get("electrolysis#low-salt"));
    }

    @Test
    void statesOfTheRunningController() {
        start();

        assertEquals(new QuantityType<>("26.5 °C"), states.get("temperature#value"));
        assertEquals(new DecimalType("7.43"), states.get("ph#value"));
        assertEquals(new QuantityType<>("2.80 kg/m³"), states.get("salt#value"));
        assertEquals(new QuantityType<>("40 %"), states.get("electrolysis#setpoint"));
        assertEquals(new QuantityType<>("7355 h"), states.get("electrolysis#total-hours"));
        assertEquals(new StringType("ON"), states.get("output1#mode"));
        assertEquals(OnOffType.ON, states.get("output1#state"));
        assertEquals(OnOffType.OFF, states.get("status#alarm"));
    }

    @Test
    void controllerWithoutElectrolysis() {
        controller.holding.put(0x06, 0b1110);
        controller.holding.put(0x0D, 0b1110);
        start();

        assertEquals(Set.of("status", "flow", "ph", "chlorine", "output1", "output2", "output3", "output4", "inputs"),
                groups());
        assertFalse(states.containsKey("electrolysis#low-salt"));
        assertTrue(controller.requests.stream().noneMatch(r -> r.startsWith("input 0x4")),
                controller.requests.toString());
    }

    @Test
    void moduleIsAddedLater() {
        start();
        assertFalse(groups().contains("chlorine"));

        controller.holding.merge(0x06, 1 << 2, (a, b) -> a | b); // ORP
        controller.input.put(0x81, 712);
        scheduler.runPeriodic();

        assertTrue(groups().contains("chlorine"));
        assertNotNull(thing.getChannel(new ChannelUID(THING_UID, "chlorine", "orp")));
        assertNull(thing.getChannel(new ChannelUID(THING_UID, "chlorine", "ppm")));
        assertEquals(new QuantityType<>("712 mV"), states.get("chlorine#orp"));
    }

    @Test
    void disabledElectrolysisKeepsItsChannels() {
        start();
        controller.holding.put(0x0D, 0x8032);
        scheduler.runPeriodic();

        assertTrue(groups().contains("electrolysis"));
        assertEquals(UnDefType.UNDEF, states.get("electrolysis#low-salt"));
    }

    @Test
    void failedDetectionIsRepeatedAndDoesNotChangeChannels() {
        controller.reachable = false;
        start();

        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);
        verify(callback, never()).thingUpdated(any());

        controller.reachable = true;
        scheduler.runDelayed();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertTrue(groups().contains("salt"));
        assertEquals(new DecimalType("7.43"), states.get("ph#value"));
    }

    @Test
    void otherDeviceIsNeitherReadNorWritten() {
        start();
        Set<String> groups = groups();
        controller.holding.put(0x03, 1);
        controller.holding.put(0x06, 0b100);
        scheduler.runPeriodic();

        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
        assertEquals(groups, groups(), "channels are kept");
        controller.requests.clear();
        command("output1#mode", new StringType("OFF"));
        assertEquals(List.of(), controller.requests);
        scheduler.runPeriodic();
        assertTrue(controller.requests.stream().allMatch("holding 0x02+12"::equals), controller.requests.toString());

        controller.holding.put(0x03, 178);
        controller.holding.put(0x06, 39539);
        states.clear();
        scheduler.runPeriodic();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(new DecimalType("7.43"), states.get("ph#value"));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Reading

    @Test
    void saltIsUndefinedWhileThePolarityChanges() {
        start();
        controller.input.put(0xC0, 6);
        controller.input.put(0xC1, 0);
        scheduler.runPeriodic();
        assertEquals(UnDefType.UNDEF, states.get("salt#value"));

        controller.input.put(0xC0, 32768);
        controller.input.put(0xC1, 271);
        scheduler.runPeriodic();
        assertEquals(new QuantityType<>("2.71 kg/m³"), states.get("salt#value"));
    }

    @Test
    void rejectedGapIsLeftOut() {
        controller.rejected.add(0x4F); // not in the register table
        start();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(new QuantityType<>("4.80 A"), states.get("electrolysis#current"));
        assertEquals(new DecimalType("7.43"), states.get("ph#value"));
    }

    @Test
    void rejectedRegisterDoesNotAffectOthers() {
        controller.rejected.add(0x100); // digital inputs
        start();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(UnDefType.UNDEF, states.get("inputs#input1"));
        assertEquals(OnOffType.ON, states.get("output1#state"));

        controller.rejected.clear();
        scheduler.runPeriodic();
        assertNotEquals(UnDefType.UNDEF, states.get("inputs#input1"));
    }

    @Test
    void unreachableControllerGetsSingleRequestsWithGrowingDelay() {
        start();
        controller.reachable = false;
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);
        controller.requests.clear();

        List<Long> delays = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            delays.add(scheduler.lastDelaySeconds);
            scheduler.runPeriodic(); // the poll loop pauses
            scheduler.runDelayed();
        }

        assertEquals(List.of(30L, 60L, 120L, 240L, 480L, 600L, 600L), delays);
        assertEquals(7, controller.requests.size(), "one request per attempt");
        assertEquals(1, controller.lastMaxTries);
    }

    @Test
    void controllerReturnsAfterConnectionLoss() {
        start();
        controller.reachable = false;
        scheduler.runPeriodic();
        controller.input.put(0x51, 720);
        controller.reachable = true;
        scheduler.runDelayed();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(new DecimalType("7.2"), states.get("ph#value"));

        controller.input.put(0x51, 730);
        scheduler.runPeriodic();
        assertEquals(new DecimalType("7.3"), states.get("ph#value"), "polling continues");
    }

    @Test
    void busyControllerIsReadCompletelyAfterConnectionLoss() {
        start();
        controller.reachable = false;
        scheduler.runPeriodic();
        controller.holding.put(0x57, 730);
        controller.reachable = true;
        controller.busyAnswers = 1;
        scheduler.runDelayed();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(new DecimalType("7.3"), states.get("ph#setpoint"));
    }

    @Test
    void requestWithoutAnswerDoesNotStopPolling() {
        start();
        controller.dropAnswers = true;
        scheduler.runPeriodic();
        controller.dropAnswers = false;
        controller.input.put(0x51, 700);
        scheduler.runPeriodic();

        assertEquals(new DecimalType(7), states.get("ph#value"));
    }

    @Test
    void bridgeReturningDoesNotMakeTheThingOnline() {
        start();
        handler.bridgeStatusChanged(new ThingStatusInfo(ThingStatus.OFFLINE, ThingStatusDetail.NONE, null));
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE);

        handler.bridgeStatusChanged(new ThingStatusInfo(ThingStatus.ONLINE, ThingStatusDetail.NONE, null));
        assertEquals(ThingStatus.UNKNOWN, thing.getStatus());

        scheduler.runPeriodic();
        assertEquals(ThingStatus.ONLINE, thing.getStatus());
    }

    private void bridgeStatus(ThingStatus status) {
        handler.bridgeStatusChanged(new ThingStatusInfo(status, ThingStatusDetail.NONE, null));
    }

    @Test
    void unreachableControllerIsReportedAgainAfterTheBridgeReturned() {
        start();
        controller.reachable = false;
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);

        bridgeStatus(ThingStatus.OFFLINE);
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE);
        bridgeStatus(ThingStatus.ONLINE);
        assertEquals(0, scheduler.lastDelaySeconds, "the next try does not wait for the grown delay");
        scheduler.runDelayed();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);

        controller.reachable = true;
        scheduler.runDelayed();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
    }

    @Test
    void otherDeviceIsReportedAgainAfterConnectionLoss() {
        start();
        controller.holding.put(0x03, 1);
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);

        controller.reachable = false;
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);
        controller.reachable = true;
        scheduler.runDelayed();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
    }

    @Test
    void otherDeviceIsReportedAgainAfterTheBridgeReturned() {
        start();
        controller.holding.put(0x03, 1);
        scheduler.runPeriodic();
        bridgeStatus(ThingStatus.OFFLINE);
        bridgeStatus(ThingStatus.ONLINE);
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
    }

    @Test
    void refreshDoesNotReadAnotherDevice() {
        controller.rejected.add(0x100); // no known value a refresh could repeat
        start();
        controller.holding.put(0x03, 1);
        scheduler.runPeriodic();
        controller.rejected.clear();
        controller.requests.clear();
        command("inputs#input1", RefreshType.REFRESH);

        assertEquals(List.of(), controller.requests);
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
    }

    @Test
    void answerAfterTheBridgeWentOfflineIsIgnored() {
        start();
        controller.hold = true;
        scheduler.runPeriodic();
        controller.closed = true;
        bridgeStatus(ThingStatus.OFFLINE);
        controller.release();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE);

        controller.hold = false;
        controller.closed = false;
        bridgeStatus(ThingStatus.ONLINE);
        scheduler.runPeriodic();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
    }

    @Test
    void invalidConfigurationIsStillReportedAfterTheBridgeReturned() {
        start(Map.of("refresh", 1));
        bridgeStatus(ThingStatus.OFFLINE);
        bridgeStatus(ThingStatus.ONLINE);
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
    }

    @ParameterizedTest
    @ValueSource(ints = { 10, 11 }) // gateway path unavailable, target device failed to respond
    void gatewayWithoutAnswerOfTheControllerIsAConnectionLoss(int code) {
        controller.gatewayError = code;
        start();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);

        controller.gatewayError = 0;
        scheduler.runDelayed();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);

        controller.gatewayError = code;
        controller.requests.clear();
        scheduler.runPeriodic();
        scheduler.runPeriodic();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);
        assertEquals(1, controller.requests.size(), "further requests wait for the growing delay");
    }

    @Test
    void controllerThatIsBusyFromTheStartIsReported() {
        controller.busyAnswers = 2;
        start();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);

        scheduler.runPeriodic();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
    }

    @Test
    void reconnectRequestWithoutAnswerDoesNotStopReconnecting() {
        start();
        controller.reachable = false;
        scheduler.runPeriodic();
        CompletableFuture<?> request = new CompletableFuture<>();
        controller.unanswered = request;
        scheduler.runDelayed();
        controller.unanswered = null;
        controller.reachable = true;
        controller.requests.clear();
        scheduler.runDelayed();
        assertEquals(List.of(), controller.requests, "the request is still running");

        request.complete(null);
        scheduler.runDelayed();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
    }

    @Test
    void returningBridgeMayLeadToAnotherDevice() {
        start();
        bridgeStatus(ThingStatus.OFFLINE);
        controller.holding.put(0x03, 1);
        controller.requests.clear();
        bridgeStatus(ThingStatus.ONLINE);
        scheduler.runFastPoll(); // may be due before the identification
        command("output1#mode", new StringType("OFF"));

        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
        assertEquals(List.of("holding 0x02+12"), controller.requests);
        assertEquals(List.of(), controller.writes);
    }

    @Test
    void commandsAreDiscardedUntilTheControllerIsIdentifiedAgain() {
        start();
        bridgeStatus(ThingStatus.OFFLINE);
        bridgeStatus(ThingStatus.ONLINE);
        controller.hold = true;
        scheduler.runDelayed();
        command("output1#mode", new StringType("OFF"));
        controller.hold = false;
        states.clear();
        controller.release();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(List.of(), controller.writes);
        assertEquals(new DecimalType("7.43"), states.get("ph#value"), "all values are read again");
    }

    @Test
    void bridgeIsOfflineAtTheStart() {
        controller.closed = true;
        start();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE);

        controller.closed = false;
        bridgeStatus(ThingStatus.ONLINE);
        scheduler.runDelayed();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
    }

    @Test
    void reasonOfTheConnectionLossIsReportedCompletely() {
        controller.noResponse = "IO error, EOF=false, message='timeout'";
        controller.reachable = false;
        start();

        assertEquals("@text/offline.communication-error [\"IO error; EOF=false; message='timeout'\"]",
                thing.getStatusInfo().getDescription());
    }

    @Test
    void controllerWithoutModulesIsNotReportedAsOtherManufacturer() {
        controller.holding.put(0x06, 0);
        start();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
        assertEquals("@text/offline.no-modules", thing.getStatusInfo().getDescription());
    }

    @Test
    void resetBitIsClearedAfterTheWriteWasLost() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.lostWrites = 1;
        scheduler.runDelayed();
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR);
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56));

        scheduler.runDelayed();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void resetBitIsClearedAfterTheControllerWasBusy() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.busyWrites = 1;
        scheduler.runDelayed();
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56), "no immediate retry");

        scheduler.runPeriodic();
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void resetBitIsClearedAfterACommandDuringTheClearing() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.hold = true;
        scheduler.runDelayed(); // the pulse ends, the block is read
        controller.release(); // the register is read before it is written
        controller.release(); // the write that clears the bit is in flight
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.hold = false;
        controller.release();
        assertEquals(List.of(PH_CONTROL_WORD | RESET_BIT, PH_CONTROL_WORD, PH_CONTROL_WORD | RESET_BIT).stream()
                .map("0x56=[%d]"::formatted).toList(), controller.writes);

        scheduler.runDelayed();
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void resetPulseDoesNotReachAnotherDevice() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.holding.put(0x03, 1);
        scheduler.runPeriodic();
        controller.requests.clear();
        controller.writes.clear();
        scheduler.runDelayedDespiteCancel(); // the end of the pulse may already have started
        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
        assertEquals(List.of(), controller.requests);
        assertEquals(List.of(), controller.writes);

        controller.holding.put(0x03, 178);
        scheduler.runPeriodic();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void newCommandClearsAResetBitTheControllerKept() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.ignoreWrites = true;
        scheduler.runDelayed();
        controller.ignoreWrites = false;
        scheduler.runPeriodic();
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56));

        command("ph#reset-pump-stop", OnOffType.ON);
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void missingCommunicationInterfaceDoesNotStopPolling() {
        start();
        controller.closed = true;
        assertDoesNotThrow(scheduler::runPeriodic);

        controller.closed = false;
        controller.input.put(0x51, 700);
        scheduler.runPeriodic();
        assertEquals(new DecimalType(7), states.get("ph#value"));
    }

    @Test
    void refreshOfCurrentValuesDoesNotRead() {
        start();
        controller.requests.clear();
        states.clear();
        command("ph#setpoint", RefreshType.REFRESH);
        command("electrolysis#low-salt", RefreshType.REFRESH);

        assertEquals(List.of(), controller.requests);
        assertEquals(Map.of("ph#setpoint", new DecimalType("7.2"), "electrolysis#low-salt", OnOffType.ON), states,
                "a new link gets the last state");
    }

    @Test
    void invalidConfiguration() {
        start(Map.of("refresh", 5));

        assertStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR);
        assertEquals(List.of(), controller.requests);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Writing

    @Test
    void outputIsSwitchedWithoutChangingItsPrograms() {
        start();
        command("output1#mode", new StringType("OFF"));
        assertEquals(819, controller.holding.get(0x110));
        assertEquals(new StringType("OFF"), states.get("output1#mode"));

        controller.holding.put(0x110, 0x4000 | 0x222); // programs changed at the controller since the last poll
        command("output1#mode", new StringType("AUTO"));
        assertEquals(0x8000 | 0x222, controller.holding.get(0x110));
    }

    @ParameterizedTest
    @CsvSource({ "1, 0x110, 0x110", "2, 0x118, 0x112", "3, 0x120, 0x114", "4, 0x128, 0x116" })
    void everyOutputHasItsOwnRegisters(int output, int modeRegister, int stateRegister) {
        List.of(0x110, 0x118, 0x120, 0x128).forEach(register -> controller.holding.put(register, 0x333));
        List.of(0x110, 0x112, 0x114, 0x116).forEach(register -> controller.input.put(register, 0));
        start();
        controller.input.put(stateRegister, 1); // the relay follows the mode
        command("output" + output + "#mode", new StringType("ON"));

        assertEquals(List.of("0x%02X=[%d]".formatted(modeRegister, 0x4333)), controller.writes);
        for (int i = 1; i <= 4; i++) {
            assertEquals(new StringType(i == output ? "ON" : "OFF"), states.get("output" + i + "#mode"));
            assertEquals(OnOffType.from(i == output), states.get("output" + i + "#state"));
        }
    }

    @Test
    void relayStateIsReadAfterSwitching() {
        start();
        controller.input.put(0x110, 0); // the relay follows the mode
        command("output1#mode", new StringType("OFF"));

        assertEquals(OnOffType.OFF, states.get("output1#state"));
    }

    @Test
    void unchangedValueIsNotWritten() {
        start();
        command("electrolysis#setpoint", new QuantityType<>("40 %"));
        command("output1#mode", new StringType("ON"));
        assertEquals(List.of(), controller.writes);

        command("electrolysis#setpoint", new QuantityType<>("50 %"));
        assertEquals(List.of("0x41=[50]"), controller.writes);
        assertEquals(new QuantityType<>("50 %"), states.get("electrolysis#setpoint"));
    }

    @Test
    void invalidCommandRestoresTheState() {
        start();
        states.clear();
        command("ph#setpoint", new DecimalType(9));

        assertEquals(List.of(), controller.writes);
        assertEquals(new DecimalType("7.2"), states.get("ph#setpoint"));
    }

    @Test
    void onlyTheLastOfSeveralWaitingCommandsIsWritten() {
        start();
        controller.hold = true;
        scheduler.runPeriodic(); // a poll is in flight
        for (int value = 41; value <= 60; value++) {
            command("electrolysis#setpoint", new DecimalType(value));
        }
        controller.hold = false;
        controller.release();

        assertEquals(List.of("0x41=[60]"), controller.writes);
    }

    @Test
    void commandsAreNotKeptWhileTheControllerIsUnreachable() {
        start();
        controller.reachable = false;
        command("output1#mode", new StringType("OFF")); // fails
        command("output1#mode", new StringType("OFF")); // discarded
        controller.reachable = true;
        scheduler.runDelayed();
        scheduler.runPeriodic();

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(List.of(), controller.writes);
        assertEquals(new StringType("ON"), states.get("output1#mode"));
    }

    @Test
    void waitingCommandIsDiscardedWhenTheConnectionIsLost() {
        start();
        controller.hold = true;
        scheduler.runPeriodic();
        command("output1#mode", new StringType("OFF"));
        controller.hold = false;
        controller.reachable = false;
        controller.release();
        controller.reachable = true;
        scheduler.runDelayed();

        assertEquals(List.of(), controller.writes);
    }

    @Test
    void rejectedWriteRestoresTheState() {
        start();
        controller.rejectWrites = true;
        states.clear();
        command("electrolysis#setpoint", new DecimalType(50));

        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(new QuantityType<>("40 %"), states.get("electrolysis#setpoint"));
    }

    @Test
    void pumpStopIsResetWithAPulse() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56));
        assertEquals(2, scheduler.lastDelaySeconds);
        scheduler.runPeriodic();
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56), "a poll does not shorten the pulse");

        scheduler.runDelayed();
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
        assertEquals(OnOffType.OFF, states.get("ph#reset-pump-stop"));
    }

    @Test
    void resetBitClearedByTheControllerIsNotWrittenAgain() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.holding.put(0x56, PH_CONTROL_WORD);
        scheduler.runDelayed();

        assertEquals(1, controller.writes.size());
        assertEquals(OnOffType.OFF, states.get("ph#reset-pump-stop"));
    }

    @Test
    void interruptedResetPulseIsFinishedAfterReconnect() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        controller.reachable = false;
        scheduler.runPeriodic();
        controller.reachable = true;
        scheduler.runDelayed();

        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    @Test
    void resetBitTheControllerKeepsIsNotWrittenEndlessly() {
        start();
        controller.ignoreWrites = true;
        controller.holding.put(0x56, PH_CONTROL_WORD | RESET_BIT);
        for (int i = 0; i < 5; i++) {
            scheduler.runPeriodic();
        }
        assertEquals(1, controller.writes.size());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Clock

    @Test
    void clockIsReadOnly() {
        start();
        states.clear();
        command("status#clock", new DateTimeType("2027-01-02T03:04:05"));

        assertEquals(List.of(), controller.writes);
        assertEquals(new DateTimeType(LocalDateTime.of(2026, 8, 12, 9, 0, 5).atZone(ZONE)), states.get("status#clock"));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Dispose

    @Test
    void answersAfterDisposeAreIgnored() {
        start();
        controller.hold = true;
        scheduler.runPeriodic();
        command("output1#mode", new StringType("OFF"));
        handler.dispose();
        clearInvocations(callback);
        controller.hold = false;
        controller.requests.clear();
        controller.release();
        scheduler.runPeriodic();
        scheduler.runDelayed();

        verify(callback, never()).statusUpdated(any(), any());
        verify(callback, never()).stateUpdated(any(), any());
        assertEquals(List.of(), controller.requests);
        assertEquals(List.of(), controller.writes);
    }

    @Test
    @Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void nothingWaitsForARunningRequest() throws InterruptedException {
        start();
        CountDownLatch answerAllowed = new CountDownLatch(1);
        ExecutorService transport = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "modbus-transport");
            thread.setDaemon(true);
            return thread;
        });
        controller.answerIn(transport, answerAllowed);
        controller.requests.clear();
        scheduler.runPeriodic();
        command("output1#mode", new StringType("OFF"));
        handler.dispose();
        assertEquals(1, controller.requests.size());
        clearInvocations(callback);

        answerAllowed.countDown();
        transport.shutdown();
        assertTrue(transport.awaitTermination(20, TimeUnit.SECONDS));

        verify(callback, never()).statusUpdated(any(), any());
        verify(callback, never()).stateUpdated(any(), any());
        assertEquals(1, controller.requests.size());
        assertEquals(List.of(), controller.writes);
    }

    @Test
    void handlerIsDisposedAfterItsBridgeWasRemoved() {
        start();
        when(callback.getBridge(BRIDGE_UID)).thenReturn(null);

        assertDoesNotThrow(handler::dispose);
    }

    @Test
    void reinitializedHandlerFinishesTheResetPulse() {
        start();
        command("ph#reset-pump-stop", OnOffType.ON);
        handler.dispose();
        scheduler.runDelayed();
        assertEquals(PH_CONTROL_WORD | RESET_BIT, controller.holding.get(0x56));

        handler.initialize();
        scheduler.runPeriodic();
        assertStatus(ThingStatus.ONLINE, ThingStatusDetail.NONE);
        assertEquals(PH_CONTROL_WORD, controller.holding.get(0x56));
    }

    // ---------------------------------------------------------------------------------------------------------

    private static class FakeController implements ModbusCommunicationInterface {
        final Map<Integer, Integer> input = new HashMap<>();
        final Map<Integer, Integer> holding = new HashMap<>();
        final Set<Integer> rejected = new HashSet<>();
        final List<String> requests = new ArrayList<>();
        final List<String> writes = new ArrayList<>();
        private final List<Runnable> held = new ArrayList<>();
        boolean reachable = true;
        boolean closed;
        boolean hold;
        boolean rejectWrites;
        boolean ignoreWrites;
        /** Whether requests end without calling back. */
        boolean dropAnswers;
        /** Request that is running until the test completes it, without ever calling back. */
        @Nullable
        CompletableFuture<?> unanswered;
        /** Exception code a gateway sends instead of the controller, 0 if none. */
        int gatewayError;
        /** Number of writes that fail with a timeout. */
        int lostWrites;
        /** Number of writes the controller answers with "busy". */
        int busyWrites;
        String noResponse = "No response";
        /** Number of reads the controller answers with "busy". */
        int busyAnswers;
        int lastMaxTries;
        private @Nullable ExecutorService transport;
        private CountDownLatch answerAllowed = new CountDownLatch(0);

        FakeController() {
            holding.putAll(Map.of(0x03, 178, 0x04, 0x2016, 0x05, 12, 0x06, 39539, 0x07, 1, 0x08, 400, 0x0B, 4711, 0x0D,
                    0x8033));
            holding.putAll(Map.of(0x41, 40, 0x42, 10, 0x56, PH_CONTROL_WORD, 0x57, 720, 0x110, 17203));
            holding.putAll(Map.of(0xF0, 26 << 8 | 8, 0xF1, 12 << 8 | 9, 0xF2, 5));
            input.putAll(Map.of(0x40, 32769, 0x41, 40, 0x42, 40, 0x43, 480, 0x44, 644, 0x46, 77, 0x47, 130, 0x48, 7355,
                    0x4A, 7353));
            input.putAll(Map.of(0x51, 743, 0xB1, 265, 0xC0, 32768, 0xC1, 280, 0x110, 1));
        }

        /** Answers in the given transport thread once the latch is open, even if the request is cancelled. */
        void answerIn(ExecutorService transport, CountDownLatch answerAllowed) {
            this.transport = transport;
            this.answerAllowed = answerAllowed;
        }

        private void answerWhenAllowed(Runnable answer) {
            while (true) {
                try {
                    answerAllowed.await();
                    break;
                } catch (InterruptedException e) {
                    // the answer of a cancelled request may already be on its way
                }
            }
            answer.run();
        }

        void release() {
            List<Runnable> answers = new ArrayList<>(held);
            held.clear();
            answers.forEach(Runnable::run);
        }

        private Future<?> answer(Runnable answer) {
            ExecutorService executor = transport;
            if (executor != null) {
                return executor.submit(() -> answerWhenAllowed(answer));
            }
            CompletableFuture<?> request = unanswered;
            if (request != null) {
                return request;
            }
            if (dropAnswers) {
                return CompletableFuture.completedFuture(null);
            }
            if (hold) {
                held.add(answer);
                return new CompletableFuture<>();
            }
            answer.run();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public Future<?> submitOneTimePoll(ModbusReadRequestBlueprint request, ModbusReadCallback resultCallback,
                ModbusFailureCallback<ModbusReadRequestBlueprint> failureCallback) {
            if (closed) {
                throw new IllegalStateException("closed");
            }
            boolean isHolding = request.getFunctionCode() == ModbusReadFunctionCode.READ_MULTIPLE_REGISTERS;
            int start = request.getReference();
            requests.add("%s 0x%02X+%d".formatted(isHolding ? "holding" : "input", start, request.getDataLength()));
            lastMaxTries = request.getMaxTries();
            return answer(() -> {
                if (gatewayError != 0) {
                    failureCallback.handle(new AsyncModbusFailure<>(request, new Rejection(gatewayError)));
                    return;
                }
                if (reachable && busyAnswers > 0) {
                    busyAnswers--;
                    failureCallback.handle(new AsyncModbusFailure<>(request,
                            new Rejection(ModbusSlaveErrorResponseException.SLAVE_DEVICE_BUSY)));
                    return;
                }
                int[] values = new int[request.getDataLength()];
                for (int i = 0; i < values.length; i++) {
                    if (reachable && !isHolding && rejected.contains(start + i)) {
                        failureCallback.handle(new AsyncModbusFailure<>(request,
                                new Rejection(ModbusSlaveErrorResponseException.ILLEGAL_DATA_ACCESS)));
                        return;
                    }
                    values[i] = Objects.requireNonNullElse((isHolding ? holding : input).get(start + i), 0);
                }
                if (reachable) {
                    resultCallback.handle(new AsyncModbusReadResult(request, new ModbusRegisterArray(values)));
                } else {
                    failureCallback.handle(new AsyncModbusFailure<>(request, new Exception(noResponse)));
                }
            });
        }

        @Override
        public Future<?> submitOneTimeWrite(ModbusWriteRequestBlueprint request, ModbusWriteCallback resultCallback,
                ModbusFailureCallback<ModbusWriteRequestBlueprint> failureCallback) {
            if (closed) {
                throw new IllegalStateException("closed");
            }
            ModbusRegisterArray registers = ((ModbusWriteRegisterRequestBlueprint) request).getRegisters();
            return answer(() -> {
                if (busyWrites > 0) {
                    busyWrites--;
                    failureCallback.handle(new AsyncModbusFailure<>(request,
                            new Rejection(ModbusSlaveErrorResponseException.SLAVE_DEVICE_BUSY)));
                    return;
                }
                if (!reachable || lostWrites > 0) {
                    lostWrites--;
                    failureCallback.handle(new AsyncModbusFailure<>(request, new Exception("No response")));
                    return;
                }
                if (rejectWrites) {
                    failureCallback.handle(new AsyncModbusFailure<>(request,
                            new Rejection(ModbusSlaveErrorResponseException.ILLEGAL_DATA_ACCESS)));
                    return;
                }
                List<Integer> values = new ArrayList<>();
                for (int i = 0; i < registers.size(); i++) {
                    values.add(registers.getRegister(i));
                    if (!ignoreWrites) {
                        holding.put(request.getReference() + i, registers.getRegister(i));
                    }
                }
                writes.add("0x%02X=%s".formatted(request.getReference(), values));
                resultCallback
                        .handle(new AsyncModbusWriteResult(request, () -> request.getFunctionCode().getFunctionCode()));
            });
        }

        @Override
        public ModbusSlaveEndpoint getEndpoint() {
            return new ModbusTCPSlaveEndpoint("192.0.2.1", 502, true);
        }

        @Override
        public PollTask registerRegularPoll(ModbusReadRequestBlueprint request, long pollPeriodMillis,
                long initialDelayMillis, ModbusReadCallback resultCallback,
                ModbusFailureCallback<ModbusReadRequestBlueprint> failureCallback) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean unregisterRegularPoll(PollTask task) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close() {
        }
    }

    /** Scheduler whose jobs run when the test asks for it. */
    private static class ManualScheduler {
        final ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        private final List<Job> periodic = new ArrayList<>();
        private final List<Job> delayed = new ArrayList<>();
        /** Delay of the last delayed job. */
        long lastDelaySeconds;

        ManualScheduler() {
            doAnswer(inv -> add(periodic, inv.getArgument(0))).when(executor).scheduleWithFixedDelay(any(), anyLong(),
                    anyLong(), any());
            doAnswer(inv -> {
                lastDelaySeconds = inv.getArgument(2, TimeUnit.class).toSeconds(inv.getArgument(1, Long.class));
                return add(delayed, inv.getArgument(0));
            }).when(executor).schedule(any(Runnable.class), anyLong(), any());
        }

        private static ScheduledFuture<?> add(List<Job> jobs, Runnable task) {
            Job job = new Job(task);
            jobs.add(job);
            return job.future;
        }

        void runPeriodic() {
            run(new ArrayList<>(periodic));
        }

        /** Runs only the job with the short poll interval, which is scheduled last. */
        void runFastPoll() {
            run(List.of(periodic.getLast()));
        }

        /** Cancelling does not stop a job that has already started. */
        void runDelayedDespiteCancel() {
            delayed.forEach(job -> job.cancelled = false);
            runDelayed();
        }

        void runDelayed() {
            List<Job> jobs = new ArrayList<>(delayed);
            delayed.clear();
            run(jobs);
        }

        private static void run(List<Job> jobs) {
            jobs.stream().filter(job -> !job.cancelled).forEach(job -> job.task.run());
        }
    }

    private static class Job {
        final Runnable task;
        final ScheduledFuture<?> future = mock(ScheduledFuture.class);
        boolean cancelled;

        Job(Runnable task) {
            this.task = task;
            when(future.cancel(anyBoolean())).thenAnswer(inv -> {
                cancelled = true;
                return true;
            });
        }
    }

    private static class Rejection extends ModbusSlaveErrorResponseException {
        private static final long serialVersionUID = 1L;
        private final int code;

        Rejection(int code) {
            this.code = code;
        }

        @Override
        public int getExceptionCode() {
            return code;
        }

        @Override
        public @Nullable String getMessage() {
            return "Modbus exception " + code;
        }
    }
}
