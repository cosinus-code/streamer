/*
 * Copyright 2025 Cosinus Software
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package org.cosinus.strim.ui.view;

import lombok.Getter;

import java.util.Optional;

import static java.util.Arrays.stream;
import static org.cosinus.swing.image.icon.IconProvider.ICON_BINARY;
import static org.cosinus.swing.image.icon.IconProvider.ICON_IMAGE;
import static org.cosinus.swing.image.icon.IconProvider.ICON_MAP;
import static org.cosinus.swing.image.icon.IconProvider.ICON_TEXT_EDITOR;
import static org.cosinus.swing.image.icon.IconProvider.ICON_VIEW_DETAILS;
import static org.cosinus.swing.image.icon.IconProvider.ICON_VIEW_GRID;
import static org.cosinus.swing.image.icon.IconProvider.ICON_VIEW_ICON;
import static org.cosinus.swing.image.icon.IconProvider.ICON_VIEW_TREE;

@Getter
public enum View {

    ICON("view-icon", ICON_VIEW_ICON),
    GRID("view-grid", ICON_VIEW_GRID),
    DETAILS("view-details", ICON_VIEW_DETAILS),
    TREE("view-tree", ICON_VIEW_TREE),
    TEXT_EDITOR("text-editor", ICON_TEXT_EDITOR),
    IMAGE_VIEWER("image-viewer", ICON_IMAGE),
    BINARY_VIEWER("binary-viewer", ICON_BINARY),
    MAP_VIEWER("map-viewer", ICON_MAP);

    private final String key;

    private final String iconName;

    View(String key, String iconName) {
        this.key = key;
        this.iconName = iconName;
    }

    public static Optional<View> findByName(String name) {
        return stream(values())
            .filter(value ->
                value.name().equalsIgnoreCase(name) ||
                value.getKey().equalsIgnoreCase(name))
            .findFirst();
    }
}
