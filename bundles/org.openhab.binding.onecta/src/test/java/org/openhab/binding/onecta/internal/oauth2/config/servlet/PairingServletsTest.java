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
package org.openhab.binding.onecta.internal.oauth2.config.servlet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.openhab.binding.onecta.internal.constants.OnectaBridgeConstants.*;

import java.util.stream.Stream;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openhab.binding.onecta.internal.handler.OnectaBridgeHandler;
import org.openhab.binding.onecta.internal.oauth2.auth.OAuthException;
import org.openhab.binding.onecta.internal.oauth2.config.OAuthAuthorizationHandler;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingRegistry;
import org.openhab.core.thing.ThingTypeUID;
import org.openhab.core.thing.ThingUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests for selecting the bridge to pair in {@link PairAccountServlet} and {@link ForwardToLoginServlet}.
 *
 * @author Christian Schreiner - Initial contribution
 */
@ExtendWith(MockitoExtension.class)
@NonNullByDefault
public class PairingServletsTest {

    private static final String SCRIPT = "<script>alert(1)</script>";
    private static final String LOGIN_URL = "https://idp.example.org/authorize";

    private @Mock @NonNullByDefault({}) ThingRegistry thingRegistry;
    private @Mock @NonNullByDefault({}) OAuthAuthorizationHandler authorizationHandler;
    private @Mock @NonNullByDefault({}) HttpServletRequest request;

    @BeforeEach
    public void setUp() {
        Thing accountA = thing(THING_TYPE_BRIDGE, "onecta:account:a");
        Thing accountB = thing(THING_TYPE_BRIDGE, "onecta:account:b");
        Thing gateway = thing(THING_TYPE_GATEWAY, "onecta:gateway:a:unit");
        lenient().when(request.getRequestURL()).thenReturn(new StringBuffer("https://openhab/onecta/pair"));
        lenient().when(thingRegistry.stream()).thenAnswer(invocation -> Stream.of(accountA, accountB, gateway));
    }

    @Test
    public void authorizationUsesTheSelectedBridgeAsHandle() {
        requestLoginFor("onecta:account:b");
        lenient().when(request.getParameter(ForwardToLoginServlet.RETURN_URL_PARAMETER_NAME))
                .thenReturn("https://openhab/onecta/result");
        when(authorizationHandler.getAuthorizationUrl("https://openhab/onecta/result")).thenReturn(LOGIN_URL);

        String destination = new ForwardToLoginServlet(authorizationHandler, thingRegistry)
                .getRedirectionDestination(request);

        assertEquals(LOGIN_URL, destination);
        verify(authorizationHandler).beginAuthorization("id", "secret", "onecta:account:b");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "onecta:account:missing", "onecta:gateway:a:unit", "not a uid" })
    public void authorizationIsNotStartedForAnUnknownBridge(@Nullable String bridgeUid) {
        requestLoginFor(bridgeUid);

        String destination = new ForwardToLoginServlet(authorizationHandler, thingRegistry)
                .getRedirectionDestination(request);

        assertEquals("/onecta/pair?unknownBridge=true", destination);
        verifyNoInteractions(authorizationHandler);
    }

    @Test
    public void pairingPageOffersOnlyAccountBridges() throws Exception {
        String page = renderPairingPage();

        assertTrue(page.contains("<option value=\"onecta:account:a\">"));
        assertTrue(page.contains("<option value=\"onecta:account:b\">"));
        assertFalse(page.contains("onecta:gateway"));
        assertFalse(page.contains("There is no Onecta Account thing yet"));
    }

    @Test
    public void pairingPageAsksForABridgeWhenThereIsNone() throws Exception {
        when(thingRegistry.stream()).thenReturn(Stream.empty());

        assertTrue(renderPairingPage().contains("There is no Onecta Account thing yet"));
    }

    @Test
    public void authorizationIsNotStartedWithoutARedirectUri() {
        requestLoginFor("onecta:account:a");

        String destination = new ForwardToLoginServlet(authorizationHandler, thingRegistry)
                .getRedirectionDestination(request);

        assertEquals("/onecta/pair?missingRequestUrl=true", destination);
        verifyNoInteractions(authorizationHandler);
    }

    @Test
    public void credentialsInTheUrlAreNotAccepted() throws Exception {
        HttpServletResponse response = mock(HttpServletResponse.class);

        new ForwardToLoginServlet(authorizationHandler, thingRegistry).doGet(request, response);

        verify(response).sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        verifyNoInteractions(authorizationHandler);
    }

    @Test
    public void pairingPageEscapesRequestData() throws Exception {
        lenient().when(request.getParameter(anyString())).thenReturn(null);
        when(request.getParameter(PairAccountServlet.ONGOING_AUTHORIZATION_IN_STEP1_EXPIRES_IN_MINUTES_PARAMETER_NAME))
                .thenReturn(SCRIPT);
        when(request.getRequestURL()).thenReturn(new StringBuffer("https://openhab/\"" + SCRIPT + "/pair"));

        String page = renderPairingPage();

        assertFalse(page.contains(SCRIPT), page);
        assertEquals(2, page.split("&lt;script&gt;", -1).length - 1, page);
    }

    @Test
    public void failurePageEscapesTheErrorCode() throws Exception {
        ResourceLoader resourceLoader = mock(ResourceLoader.class);
        when(resourceLoader.loadResourceAsString("failure.html")).thenReturn("<!-- ERROR MESSAGE TEXT -->");
        when(request.getParameter(FailureServlet.OAUTH2_ERROR_PARAMETER_NAME)).thenReturn(SCRIPT);

        String page = new FailureServlet(resourceLoader).handleGetRequest(request, mock(HttpServletResponse.class));

        assertFalse(page.contains(SCRIPT), page);
        assertTrue(page.contains("&lt;script&gt;"), page);
    }

    @Test
    public void errorCodeIsEncodedInTheRedirection() {
        when(request.getParameter(ResultServlet.ERROR_PARAMETER_NAME)).thenReturn("a&b=c\r\nd");

        assertEquals("/onecta/failure?oauth2Error=a%26b%3Dc%0D%0Ad",
                new ResultServlet(authorizationHandler, thingRegistry).getRedirectionDestination(request));
    }

    @Test
    public void pairedBridgeConnectsRightAway() {
        OnectaBridgeHandler bridgeHandler = mock(OnectaBridgeHandler.class);
        Thing bridge = mock(Thing.class);
        when(bridge.getHandler()).thenReturn(bridgeHandler);
        when(thingRegistry.get(new ThingUID("onecta:account:b"))).thenReturn(bridge);
        requestResultWithCode();
        when(authorizationHandler.completeAuthorization(anyString())).thenReturn("onecta:account:b");

        String destination = new ResultServlet(authorizationHandler, thingRegistry).getRedirectionDestination(request);

        assertEquals("/onecta/success", destination);
        verify(bridgeHandler).onAccountPaired();
    }

    @Test
    public void failedPairingDoesNotConnectABridge() {
        requestResultWithCode();
        when(authorizationHandler.completeAuthorization(anyString())).thenThrow(new OAuthException("rejected"));

        String destination = new ResultServlet(authorizationHandler, thingRegistry).getRedirectionDestination(request);

        assertEquals("/onecta/failure?failedToCompleteAuthorization=true", destination);
        verify(thingRegistry, never()).get(any());
    }

    private void requestResultWithCode() {
        lenient().when(request.getParameter(ResultServlet.CODE_PARAMETER_NAME)).thenReturn("code");
        lenient().when(request.getParameter(ResultServlet.STATE_PARAMETER_NAME)).thenReturn("state");
        lenient().when(request.getParameter(ResultServlet.ERROR_PARAMETER_NAME)).thenReturn(null);
    }

    private String renderPairingPage() throws Exception {
        ResourceLoader resourceLoader = mock(ResourceLoader.class);
        when(resourceLoader.loadResourceAsString("pairing.html")).thenReturn(
                "<!-- NO BRIDGE --><!-- ERROR MESSAGE --><!-- redirect_uri --><select><!-- BRIDGE OPTIONS --></select>");
        return new PairAccountServlet(resourceLoader, thingRegistry).handleGetRequest(request,
                mock(HttpServletResponse.class));
    }

    private void requestLoginFor(@Nullable String bridgeUid) {
        lenient().when(request.getParameter(ForwardToLoginServlet.CLIENT_ID_PARAMETER_NAME)).thenReturn("id");
        lenient().when(request.getParameter(ForwardToLoginServlet.CLIENT_SECRET_PARAMETER_NAME)).thenReturn("secret");
        lenient().when(request.getParameter(ForwardToLoginServlet.BRIDGE_UID_PARAMETER_NAME)).thenReturn(bridgeUid);
    }

    private static Thing thing(ThingTypeUID thingTypeUid, String uid) {
        Thing thing = mock(Thing.class);
        lenient().when(thing.getThingTypeUID()).thenReturn(thingTypeUid);
        lenient().when(thing.getUID()).thenReturn(new ThingUID(uid));
        return thing;
    }
}
