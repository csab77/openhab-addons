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
package org.openhab.binding.onecta.internal.api.dto.units;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/**
 * @author Alexander Drent - Initial contribution
 */
public class Unit {
    @SerializedName("_id")
    private String id;
    private String type;
    private String deviceModel;
    private List<ManagementPoint> managementPoints;
    private String embeddedId;
    private String timestamp;

    public String getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public String getDeviceModel() {
        return deviceModel;
    }

    public List<ManagementPoint> getManagementPoints() {
        return managementPoints == null ? List.of() : managementPoints;
    }

    public String getEmbeddedId() {
        return embeddedId;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public ManagementPoint findManagementPointsByType(String key) {
        return getManagementPoints().stream().filter(
                managementPoint -> managementPoint != null && key.equals(managementPoint.getManagementPointType()))
                .findFirst().orElse(null);
    }
}
