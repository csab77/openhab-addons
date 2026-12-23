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

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * The {@link IdegisConfiguration} class contains the thing configuration parameters.
 *
 * @author Christian Schreiner - Initial contribution
 */
@NonNullByDefault
public class IdegisConfiguration {

    /** Poll interval of measurements, status, alarms and outputs in seconds. */
    public int refresh = 30;
    /** Poll interval of the identification and the settings in seconds. */
    public int slowRefresh = 300;
    public int maxTries = 3;
}
