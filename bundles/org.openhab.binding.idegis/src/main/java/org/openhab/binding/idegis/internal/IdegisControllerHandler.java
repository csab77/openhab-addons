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

import static org.openhab.binding.idegis.internal.IdegisBindingConstants.*;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.idegis.internal.IdegisReadPlan.Block;
import org.openhab.binding.modbus.handler.BaseModbusThingHandler;
import org.openhab.core.i18n.TimeZoneProvider;
import org.openhab.core.io.transport.modbus.ModbusReadFunctionCode;
import org.openhab.core.io.transport.modbus.ModbusReadRequestBlueprint;
import org.openhab.core.io.transport.modbus.ModbusRegisterArray;
import org.openhab.core.io.transport.modbus.ModbusWriteRegisterRequestBlueprint;
import org.openhab.core.io.transport.modbus.exception.ModbusSlaveErrorResponseException;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelGroupUID;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ChannelBuilder;
import org.openhab.core.thing.type.ChannelGroupTypeUID;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link IdegisControllerHandler} reads and controls an Idegis pool controller via Modbus.
 * <p>
 * The identification of the controller is the first block to be read, after the initialization as well as after a
 * connection loss, and is repeated with the slow poll interval. It decides which channels exist and which registers are
 * read. A failed or implausible answer never changes the channels.
 * <p>
 * Reads and writes are sent one after the other, so the first failure ends the cycle. While the controller does not
 * answer (it is often without power in winter), a single request is sent per attempt, with a growing delay. Commands
 * are never kept for later: a pump must not start hours after the command.
 * <p>
 * Most settings are kept in the non-volatile memory of the controller. They are only written on command and only if the
 * value changes. A register is read immediately before it is written because it may contain further settings.
 * <p>
 * Threading: Modbus callbacks, scheduled jobs and commands run on different threads. They change the handler state only
 * while holding the handler's monitor and only if the generation they were started with is still current. The
 * generation is incremented by every initialization and {@link #dispose()}.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
public class IdegisControllerHandler extends BaseModbusThingHandler {

    private static final int MIN_REFRESH_SECONDS = 10;
    /** Upper bound of the delay between two attempts while the controller does not answer. */
    private static final long MAX_RETRY_SECONDS = 600;
    /** Time the reset bit stays set, unless the controller clears it by itself. */
    private static final long RESET_PULSE_SECONDS = 2;

    private final Logger logger = LoggerFactory.getLogger(IdegisControllerHandler.class);

    private final TimeZoneProvider timeZoneProvider;
    /** Runs the poll loop and delayed jobs; {@link #scheduler} except in tests. */
    private final ScheduledExecutorService executor;

    private IdegisConfiguration config = new IdegisConfiguration();

    /** Incremented by every (re)initialization and dispose; callbacks of an older generation are ignored. */
    private int generation;
    private final List<ScheduledFuture<?>> pollJobs = new ArrayList<>();
    private @Nullable ScheduledFuture<?> reconnectJob;
    private @Nullable ScheduledFuture<?> resetPulseJob;

    /** Whether the last identification was plausible; until then only the identification is read. */
    private boolean identified;
    private Set<IdegisChannel> supported = Set.of();
    private List<Block> blocks = List.of();
    /** Whether requests may contain registers no channel uses; false once the controller rejected such a request. */
    private boolean readGaps = true;
    private final Set<Block> rejectedBlocks = new HashSet<>();
    private final Map<Block, Answer> lastRead = new HashMap<>();

    /** @param time {@link System#nanoTime()} of the answer */
    private record Answer(long time, ModbusRegisterArray data) {
    }

    /** Writes waiting to be sent, the last command per channel; they take precedence over reads. */
    private final Map<IdegisChannel, Runnable> writes = new EnumMap<>(IdegisChannel.class);
    /** Blocks waiting to be read, in order. */
    private final Set<Block> due = new LinkedHashSet<>();
    /** Id of the request in flight, 0 if none. */
    private long inFlight;
    private @Nullable Future<?> inFlightRequest;
    private long requestIds;

    /** Whether the controller stopped answering; the poll loop then waits for the reconnect job. */
    private boolean connectionLost;
    private long retrySeconds;

    /** Whether the controller confirmed clearing the reset bit without a later read that shows the bit cleared. */
    private boolean resetCleared;

    public IdegisControllerHandler(Thing thing, TimeZoneProvider timeZoneProvider) {
        super(thing);
        this.timeZoneProvider = timeZoneProvider;
        this.executor = scheduler;
    }

    /** For tests, which run the scheduled jobs themselves. */
    IdegisControllerHandler(Thing thing, TimeZoneProvider timeZoneProvider, ScheduledExecutorService executor) {
        super(thing);
        this.timeZoneProvider = timeZoneProvider;
        this.executor = executor;
    }

    @Override
    public void modbusInitialize() {
        config = getConfigAs(IdegisConfiguration.class);
        if (config.refresh < MIN_REFRESH_SECONDS || config.slowRefresh < MIN_REFRESH_SECONDS || config.maxTries < 1) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.configuration-error");
            return;
        }
        synchronized (this) {
            reset();
            Bridge bridge = getBridge();
            if (bridge != null && bridge.getStatus() == ThingStatus.OFFLINE) {
                updateStatus(ThingStatusDetail.BRIDGE_OFFLINE);
            } else {
                updateStatus(ThingStatus.UNKNOWN);
            }
            int gen = generation;
            pollJobs.add(
                    executor.scheduleWithFixedDelay(() -> poll(gen, true), 0, config.slowRefresh, TimeUnit.SECONDS));
            pollJobs.add(executor.scheduleWithFixedDelay(() -> poll(gen, false), config.refresh, config.refresh,
                    TimeUnit.SECONDS));
        }
    }

    @Override
    public void dispose() {
        synchronized (this) {
            reset();
        }
        try {
            super.dispose();
        } catch (IllegalStateException e) {
            // thrown if the bridge is removed together with the Thing, after the requests have been cancelled
            logger.debug("{}: disposed without bridge: {}", thing.getUID(), e.getMessage());
        }
    }

    /** Stops all jobs and forgets everything about the controller; running requests become outdated. */
    private void reset() {
        generation++;
        pollJobs.forEach(job -> job.cancel(false));
        pollJobs.clear();
        reconnectJob = cancel(reconnectJob);
        resetPulseJob = cancel(resetPulseJob);
        identified = false;
        supported = Set.of();
        blocks = List.of();
        readGaps = true;
        rejectedBlocks.clear();
        lastRead.clear();
        writes.clear();
        due.clear();
        inFlight = 0;
        inFlightRequest = null;
        connectionLost = false;
        retrySeconds = 0;
        resetCleared = false;
    }

    private static @Nullable ScheduledFuture<?> cancel(@Nullable ScheduledFuture<?> job) {
        if (job != null) {
            job.cancel(false);
        }
        return null;
    }

    /**
     * Keeps the Thing from reporting ONLINE on the bridge's word alone: a serial bridge is ONLINE as soon as the port
     * is open, even if the controller has no power.
     */
    @Override
    public synchronized void bridgeStatusChanged(ThingStatusInfo bridgeStatusInfo) {
        if (pollJobs.isEmpty()) {
            return; // not running, keep the status that tells why
        }
        if (bridgeStatusInfo.getStatus() == ThingStatus.ONLINE) {
            if (thing.getStatusInfo().getStatusDetail() == ThingStatusDetail.BRIDGE_OFFLINE) {
                updateStatus(ThingStatus.UNKNOWN);
                int gen = generation;
                cancel(reconnectJob);
                reconnectJob = executor.schedule(() -> reconnect(gen), 0, TimeUnit.SECONDS);
            }
        } else if (bridgeStatusInfo.getStatus() == ThingStatus.OFFLINE) {
            // an answer that is still on its way must not replace the status
            inFlight = 0;
            inFlightRequest = null;
            writes.clear();
            due.clear();
            resetPulseJob = cancel(resetPulseJob);
            // the bridge may return with another configuration and lead to another device
            identified = false;
            lastRead.clear();
            updateStatus(ThingStatusDetail.BRIDGE_OFFLINE);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Commands

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        synchronized (this) {
            Optional<IdegisChannel> channel = supported.stream().filter(c -> uid(c).equals(channelUID)).findFirst();
            if (command instanceof RefreshType) {
                channel.ifPresent(this::refresh);
                return;
            }
            if (!identified || connectionLost || thing.getStatus() != ThingStatus.ONLINE) {
                logger.info("{}: command {} for {} discarded, the controller is not connected", thing.getUID(), command,
                        channelUID.getId());
                return;
            }
            channel.ifPresent(c -> write(c, command));
        }
    }

    /** openHAB sends REFRESH for every new link: read only blocks older than one interval, else repeat the state. */
    private void refresh(IdegisChannel channel) {
        if (!identified || connectionLost) {
            return; // all blocks are read once the controller is identified
        }
        Block block = blockOf(channel);
        Answer last = lastRead.get(block);
        if (last == null || System.nanoTime() - last.time() > TimeUnit.SECONDS.toNanos(config.refresh)) {
            due.add(block);
            next(generation);
        } else {
            updateState(uid(channel), stateOf(channel, block, last.data()));
        }
    }

    private void write(IdegisChannel channel, Command command) {
        Optional<IntUnaryOperator> change = IdegisCodec.encode(channel, command);
        if (change.isPresent()) {
            boolean isReset = channel == IdegisChannel.PH_RESET_PUMP_STOP;
            if (isReset) {
                resetCleared = false; // a bit that is still set gets another chance to be cleared
            }
            writeRegister(channel, change.get(), isReset ? this::startResetPulse : () -> readBack(channel),
                    cause -> onWriteRejected(channel, cause));
            return;
        }
        if (channel.isWritable() && command != OnOffType.OFF) {
            logger.warn("{}: {} does not accept {}", thing.getUID(), uid(channel).getId(), command);
        }
        due.add(blockOf(channel)); // corrects the state of the item
        next(generation);
    }

    private void readBack(IdegisChannel channel) {
        due.add(blockOf(channel));
        if (channel.format() == IdegisChannel.Format.OUTPUT_MODE) {
            // the relay follows the mode
            supported.stream().filter(c -> c.group().equals(channel.group())).map(this::blockOf).forEach(due::add);
        }
    }

    /** Queues a write that reads the register, changes it and writes it back unless the value stays the same. */
    private void writeRegister(IdegisChannel channel, IntUnaryOperator change, Runnable onWritten,
            Consumer<ModbusSlaveErrorResponseException> onRejected) {
        int gen = generation;
        writes.put(channel, () -> read(gen, true, channel.register(), 1, data -> {
            int current = data.getRegister(0);
            int changed = change.applyAsInt(current);
            if (changed == current) {
                due.add(blockOf(channel));
                return;
            }
            logger.debug("{}: writing {}: {} -> {}", thing.getUID(), uid(channel).getId(), current, changed);
            write(gen, channel, changed, onWritten, onRejected);
        }, onRejected));
        next(gen);
    }

    private void onWriteRejected(IdegisChannel channel, ModbusSlaveErrorResponseException cause) {
        logger.warn("{}: the controller rejects writing {}: {}", thing.getUID(), uid(channel).getId(),
                cause.getMessage());
        due.add(blockOf(channel));
    }

    /** The reset bit is set: read the register after the pulse, {@link #checkResetBit} then clears the bit. */
    private void startResetPulse() {
        int gen = generation;
        resetCleared = false; // may have been set by the end of the previous pulse
        cancel(resetPulseJob);
        resetPulseJob = executor.schedule(() -> endResetPulse(gen), RESET_PULSE_SECONDS, TimeUnit.SECONDS);
    }

    private synchronized void endResetPulse(int gen) {
        if (gen != generation || !identified || connectionLost) {
            return;
        }
        resetPulseJob = null;
        due.add(blockOf(IdegisChannel.PH_RESET_PUMP_STOP));
        next(gen);
    }

    /**
     * Clears a reset bit that is still set after the pulse. This also covers a pulse that was interrupted by a
     * connection loss or by disposing the handler.
     */
    private void checkResetBit(boolean set) {
        if (!set) {
            resetCleared = false;
        } else if (resetPulseJob == null && !writes.containsKey(IdegisChannel.PH_RESET_PUMP_STOP)) {
            if (resetCleared) {
                logger.debug("{}: the controller keeps the reset bit of the pH pump", thing.getUID());
                return; // no endless writes to the non-volatile register
            }
            IdegisChannel channel = IdegisChannel.PH_RESET_PUMP_STOP;
            writeRegister(channel, old -> old & ~channel.mask(), () -> {
                resetCleared = true;
                due.add(blockOf(channel));
            }, cause -> logger.debug("{}: clearing the reset bit was rejected, next try with the next poll: {}",
                    thing.getUID(), cause.getMessage()));
        }
    }

    private ZoneId zone() {
        return timeZoneProvider.getTimeZone();
    }

    // ---------------------------------------------------------------------------------------------------------
    // Request queue

    private synchronized void poll(int gen, boolean slow) {
        if (gen != generation || connectionLost) {
            return;
        }
        if (slow || !identified) {
            due.add(IdegisReadPlan.IDENTITY);
        }
        if (identified) {
            blocks.stream().filter(block -> block.slow() == slow).forEach(due::add);
        }
        next(gen);
    }

    /** Sends the next request unless one is in flight. */
    private synchronized void next(int gen) {
        while (gen == generation && !isBusy()) {
            if (!writes.isEmpty()) {
                Iterator<Runnable> iterator = writes.values().iterator();
                Runnable write = iterator.next();
                iterator.remove();
                write.run();
            } else if (!due.isEmpty()) {
                Iterator<Block> iterator = due.iterator();
                Block block = iterator.next();
                iterator.remove();
                read(gen, block.holding(), block.start(), block.length(), data -> onBlock(block, data),
                        cause -> onBlockRejected(block, cause));
            } else {
                return;
            }
        }
    }

    private boolean isBusy() {
        if (inFlight == 0) {
            return false;
        }
        Future<?> request = inFlightRequest;
        if (request == null || !request.isDone()) {
            return true;
        }
        // the transport calls back within the request: a finished request has ended without an answer
        logger.debug("{}: a request ended without an answer", thing.getUID());
        inFlight = 0;
        return false;
    }

    private void read(int gen, boolean holding, int start, int length, Consumer<ModbusRegisterArray> onData,
            Consumer<ModbusSlaveErrorResponseException> onRejected) {
        ModbusReadFunctionCode function = holding ? ModbusReadFunctionCode.READ_MULTIPLE_REGISTERS
                : ModbusReadFunctionCode.READ_INPUT_REGISTERS;
        send(id -> submitOneTimePoll(new ModbusReadRequestBlueprint(getSlaveId(), function, start, length, tries()),
                result -> onAnswer(gen, id, () -> result.getRegisters().ifPresent(onData::accept)),
                failure -> onFailure(gen, id, failure.getCause(), onRejected)));
    }

    private void write(int gen, IdegisChannel channel, int value, Runnable onWritten,
            Consumer<ModbusSlaveErrorResponseException> onRejected) {
        send(id -> submitOneTimeWrite(
                new ModbusWriteRegisterRequestBlueprint(getSlaveId(), channel.register(),
                        new ModbusRegisterArray(value), false, tries()),
                result -> onAnswer(gen, id, onWritten), failure -> onFailure(gen, id, failure.getCause(), onRejected)));
    }

    /** One try per attempt while the controller does not answer: the transport logs every failed try. */
    private int tries() {
        return connectionLost ? 1 : config.maxTries;
    }

    private interface Submission {
        Future<?> submit(long id);
    }

    private void send(Submission submission) {
        long id = ++requestIds;
        inFlight = id;
        inFlightRequest = null;
        try {
            Future<?> request = submission.submit(id);
            if (inFlight == id) {
                inFlightRequest = request;
            }
        } catch (IllegalStateException e) {
            // no communication interface, e.g. the bridge is offline: skip this cycle
            logger.debug("{}: request not possible: {}", thing.getUID(), e.getMessage());
            inFlight = 0;
            writes.clear();
            due.clear();
        }
    }

    private synchronized void onAnswer(int gen, long id, Runnable action) {
        if (gen != generation || inFlight != id) {
            return;
        }
        inFlight = 0;
        inFlightRequest = null;
        connectionRestored();
        action.run();
        next(gen);
    }

    private synchronized void onFailure(int gen, long id, Exception cause,
            Consumer<ModbusSlaveErrorResponseException> onRejected) {
        if (gen != generation || inFlight != id) {
            return;
        }
        inFlight = 0;
        inFlightRequest = null;
        if (cause instanceof ModbusSlaveErrorResponseException rejection && !isGatewayError(rejection)) {
            connectionRestored();
            onRejected.accept(rejection);
            next(gen);
        } else {
            onConnectionFailed(gen, cause);
        }
    }

    /** Whether a gateway answered because the controller did not. */
    private static boolean isGatewayError(ModbusSlaveErrorResponseException rejection) {
        int code = rejection.getExceptionCode();
        return code == ModbusSlaveErrorResponseException.GATEWAY_PATH_UNVAVAILABLE
                || code == ModbusSlaveErrorResponseException.GATEWAY_TARGET_DEVICE_FAILED_TO_RESPOND;
    }

    private void onConnectionFailed(int gen, Exception cause) {
        writes.clear();
        due.clear();
        resetPulseJob = cancel(resetPulseJob);
        retrySeconds = retrySeconds == 0 ? config.refresh
                : Math.min(retrySeconds * 2, Math.max(MAX_RETRY_SECONDS, config.refresh));
        logger.debug("{}: no answer ({}), next try in {} s", thing.getUID(), cause.getMessage(), retrySeconds);
        connectionLost = true;
        reportCommunicationError(cause);
        cancel(reconnectJob);
        reconnectJob = executor.schedule(() -> reconnect(gen), retrySeconds, TimeUnit.SECONDS);
    }

    private void reportCommunicationError(Exception cause) {
        if (thing.getStatusInfo().getStatusDetail() != ThingStatusDetail.COMMUNICATION_ERROR) {
            String message = cause.getMessage();
            // the framework splits the arguments at commas and removes quotes
            String reason = message == null ? "" : message.replace('"', '\'').replace(',', ';');
            updateStatus(ThingStatusDetail.COMMUNICATION_ERROR,
                    "@text/offline.communication-error [\"" + reason + "\"]");
        }
    }

    /** Sends a single request; the modules may have changed while the controller was off. */
    private synchronized void reconnect(int gen) {
        if (gen != generation) {
            return;
        }
        reconnectJob = null;
        due.add(IdegisReadPlan.IDENTITY);
        next(gen);
        if (connectionLost && reconnectJob == null) {
            // the request could not be submitted or may end without an answer
            reconnectJob = executor.schedule(() -> reconnect(gen), retrySeconds, TimeUnit.SECONDS);
        }
    }

    private void connectionRestored() {
        if (!connectionLost) {
            return;
        }
        logger.debug("{}: the controller answers again", thing.getUID());
        connectionLost = false;
        retrySeconds = 0;
        reconnectJob = cancel(reconnectJob);
        if (identified) {
            due.addAll(blocks);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Answers

    private void onBlock(Block block, ModbusRegisterArray data) {
        lastRead.put(block, new Answer(System.nanoTime(), data));
        if (block.equals(IdegisReadPlan.IDENTITY)) {
            onIdentity(data);
            return;
        }
        if (rejectedBlocks.remove(block)) {
            logger.debug("{}: reading {} works again", thing.getUID(), block);
        }
        if (thing.getStatus() != ThingStatus.ONLINE) {
            updateStatus(ThingStatus.ONLINE);
        }
        for (IdegisChannel channel : block.channels()) {
            State state = stateOf(channel, block, data);
            updateState(uid(channel), state);
            if (channel == IdegisChannel.PH_RESET_PUMP_STOP) {
                checkResetBit(state == OnOffType.ON);
            }
        }
    }

    private State stateOf(IdegisChannel channel, Block block, ModbusRegisterArray data) {
        if (channel == IdegisChannel.ELECTROLYSIS_LOW_SALT) {
            Optional<Boolean> lowSaltMode = IdegisIdentity.of(data).lowSaltMode();
            return lowSaltMode.isPresent() ? OnOffType.from(lowSaltMode.get()) : UnDefType.UNDEF;
        }
        return IdegisCodec.decode(channel, address -> data.getRegister(address - block.start()), zone());
    }

    private void onBlockRejected(Block block, ModbusSlaveErrorResponseException cause) {
        int code = cause.getExceptionCode();
        if (code != ModbusSlaveErrorResponseException.ILLEGAL_DATA_ACCESS
                && code != ModbusSlaveErrorResponseException.ILLEGAL_DATA_VALUE
                && code != ModbusSlaveErrorResponseException.ILLEGAL_FUNCTION) {
            logger.debug("{}: reading {} failed: {}", thing.getUID(), block, cause.getMessage()); // e.g. busy
            if (!identified) {
                reportCommunicationError(cause);
            }
            return;
        }
        if (block.equals(IdegisReadPlan.IDENTITY)) {
            onUnsupportedDevice("@text/offline.unsupported-device [\"-\"]");
            return;
        }
        if (readGaps) {
            logger.debug("{}: the controller rejects reading {}, reading without gaps", thing.getUID(), block);
            readGaps = false;
            plan();
            return;
        }
        lastRead.remove(block);
        if (rejectedBlocks.add(block)) {
            logger.warn("{}: the controller rejects reading {}: {}", thing.getUID(), block, cause.getMessage());
        }
        block.channels().forEach(channel -> updateState(uid(channel), UnDefType.UNDEF));
    }

    private void onIdentity(ModbusRegisterArray data) {
        IdegisIdentity identity = IdegisIdentity.of(data);
        if (!identity.isPlausible()) {
            onUnsupportedDevice(
                    identity.implemented() == 0 && identity.isManufacturedByIdegis() ? "@text/offline.no-modules"
                            : "@text/offline.unsupported-device [\"" + identity.manufacturer() + "\"]");
            return;
        }
        identified = true;
        updateIdentityProperties(identity);
        Set<IdegisModule> modules = identity.modules();
        Set<IdegisChannel> channels = EnumSet.noneOf(IdegisChannel.class);
        Stream.of(IdegisChannel.values()).filter(c -> c.isSupported(modules)).forEach(channels::add);
        if (!channels.equals(supported)) {
            logger.debug("{}: modules {}, low salt capable: {}", thing.getUID(), modules, identity.isLowSaltCapable());
            supported = channels;
            updateChannels();
            plan();
        } else if (thing.getStatus() != ThingStatus.ONLINE) {
            due.addAll(blocks);
        }
        if (thing.getStatus() != ThingStatus.ONLINE) {
            updateStatus(ThingStatus.ONLINE);
        }
        if (supported.contains(IdegisChannel.ELECTROLYSIS_LOW_SALT)) {
            updateState(uid(IdegisChannel.ELECTROLYSIS_LOW_SALT),
                    stateOf(IdegisChannel.ELECTROLYSIS_LOW_SALT, IdegisReadPlan.IDENTITY, data));
        }
    }

    /** Another device answers: keep the channels, but neither read nor write anything else. */
    private void onUnsupportedDevice(String description) {
        identified = false;
        writes.clear();
        due.clear();
        resetPulseJob = cancel(resetPulseJob);
        ThingStatusInfo status = thing.getStatusInfo();
        if (status.getStatusDetail() != ThingStatusDetail.CONFIGURATION_ERROR
                || !description.equals(status.getDescription())) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, description);
        }
    }

    private void updateIdentityProperties(IdegisIdentity identity) {
        Map<String, String> properties = editProperties();
        Map<String, String> before = new HashMap<>(properties);
        properties.put(Thing.PROPERTY_VENDOR, identity.vendor());
        properties.put(Thing.PROPERTY_SERIAL_NUMBER, identity.serialNumber());
        properties.put(Thing.PROPERTY_HARDWARE_VERSION, Integer.toString(identity.hardwareVersion()));
        properties.put(Thing.PROPERTY_FIRMWARE_VERSION, Integer.toString(identity.firmwareVersion()));
        properties.put(PROPERTY_PRODUCT_CODE, "0x%04X".formatted(identity.productCode()));
        properties.put(PROPERTY_NOMINAL_PRODUCTION, identity.nominalProduction() + " g/h");
        properties.put(PROPERTY_LOW_SALT_CAPABLE, Boolean.toString(identity.isLowSaltCapable()));
        properties.put(PROPERTY_TECHNOLOGIES, "0x%04X".formatted(identity.implemented()));
        properties.put(PROPERTY_TECHNOLOGIES_ENABLED, "0x%04X".formatted(identity.enabled()));
        if (!properties.equals(before)) {
            updateProperties(properties);
        }
    }

    /** Creates the read plan for the supported channels and reads all blocks. */
    private void plan() {
        blocks = IdegisReadPlan.build(supported, readGaps);
        logger.debug("{}: reading {}", thing.getUID(), blocks);
        due.clear();
        due.addAll(blocks);
    }

    /** Creates the channels from the thing type, limited to the supported ones; modules can be added later. */
    private void updateChannels() {
        ThingHandlerCallback callback = getCallback();
        if (callback == null) {
            return;
        }
        Set<ChannelUID> wanted = supported.stream().map(this::uid).collect(Collectors.toSet());
        List<Channel> channels = new ArrayList<>();
        for (String group : CHANNEL_GROUPS) {
            for (ChannelBuilder builder : callback.createChannelBuilders(new ChannelGroupUID(thing.getUID(), group),
                    new ChannelGroupTypeUID(BINDING_ID, groupType(group)))) {
                Channel channel = builder.build();
                if (wanted.contains(channel.getUID())) {
                    channels.add(channel);
                }
            }
        }
        Set<ChannelUID> existing = thing.getChannels().stream().map(Channel::getUID).collect(Collectors.toSet());
        if (!existing.equals(wanted)) {
            updateThing(editThing().withoutChannels(thing.getChannels()).withChannels(channels).build());
        }
    }

    private Block blockOf(IdegisChannel channel) {
        for (Block block : blocks) {
            if (block.channels().contains(channel)) {
                return block;
            }
        }
        return IdegisReadPlan.IDENTITY;
    }

    private ChannelUID uid(IdegisChannel channel) {
        return new ChannelUID(thing.getUID(), channel.group(), channel.id());
    }
}
