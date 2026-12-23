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

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.openhab.binding.idegis.internal.IdegisChannel.Range;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Checks that thing-types.xml and {@link IdegisChannel} describe the same channels.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
@SuppressWarnings("null") // the XML API has no null annotations
class IdegisThingTypeTest {

    /** Channel type by "group#channel". */
    private static final Map<String, Element> CHANNELS = new HashMap<>();
    private static final List<String> GROUPS = new ArrayList<>();

    @BeforeAll
    static void readThingTypes() throws Exception {
        Element root;
        try (InputStream xml = IdegisThingTypeTest.class.getResourceAsStream("/OH-INF/thing/thing-types.xml")) {
            root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).getDocumentElement();
        }
        Map<String, Element> groupTypes = byId(root, "channel-group-type");
        Map<String, Element> channelTypes = byId(root, "channel-type");
        for (Element group : elements(root, "channel-group")) {
            GROUPS.add(group.getAttribute("id"));
            assertEquals(IdegisBindingConstants.groupType(group.getAttribute("id")), group.getAttribute("typeId"));
            for (Element channel : elements(get(groupTypes, group.getAttribute("typeId")), "channel")) {
                CHANNELS.put(group.getAttribute("id") + "#" + channel.getAttribute("id"),
                        get(channelTypes, channel.getAttribute("typeId")));
            }
        }
    }

    private static Element get(Map<String, Element> elements, String id) {
        return Objects.requireNonNull(elements.get(id), id);
    }

    private static List<Element> elements(Element parent, String name) {
        NodeList nodes = parent.getElementsByTagName(name);
        List<Element> result = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            result.add((Element) nodes.item(i));
        }
        return result;
    }

    private static Map<String, Element> byId(Element root, String name) {
        Map<String, Element> result = new HashMap<>();
        elements(root, name).forEach(element -> result.put(element.getAttribute("id"), element));
        return result;
    }

    @Test
    void channelsMatch() {
        assertEquals(IdegisBindingConstants.CHANNEL_GROUPS, GROUPS);
        assertEquals(Stream.of(IdegisChannel.values()).map(c -> c.group() + "#" + c.id()).sorted().toList(),
                CHANNELS.keySet().stream().sorted().toList());
    }

    @Test
    void writableChannelsMatch() {
        for (IdegisChannel channel : IdegisChannel.values()) {
            List<Element> state = elements(get(CHANNELS, channel.group() + "#" + channel.id()), "state");
            boolean readOnly = !state.isEmpty() && "true".equals(state.get(0).getAttribute("readOnly"));
            assertEquals(channel.isWritable(), !readOnly, channel.name());
            Range range = channel.range();
            if (range != null) {
                assertEquals(0, BigDecimal.valueOf(range.min(), channel.decimals())
                        .compareTo(new BigDecimal(state.get(0).getAttribute("min"))), channel.name());
                assertEquals(0, BigDecimal.valueOf(range.max(), channel.decimals())
                        .compareTo(new BigDecimal(state.get(0).getAttribute("max"))), channel.name());
            }
        }
    }
}
