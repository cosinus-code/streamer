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

package org.cosinus.strim.ui.view.map;

import org.cosinus.strim.gpx.GpxPoint;
import org.cosinus.strim.ui.action.execute.load.LoadWorkerModel;
import org.cosinus.strim.ui.view.PanelLocation;
import org.cosinus.strim.ui.view.StreamerView;
import org.cosinus.strim.ui.view.Viewer;

import java.util.List;

import static java.awt.BorderLayout.CENTER;

public class MapStreamerView extends StreamerView<GpxPoint> {

    public static final String MAP_VIEWER = "map-viewer";

    public static final String STATUS_MAP_VIEW = "status-map-view";

    public static final String STATUS_MAP_VIEW_SELECTION = "status-map-view-selection";

    private MapModel mapModel;

    public MapStreamerView(PanelLocation location) {
        super(location);
    }

    @Override
    public void initComponents() {
        super.initComponents();

        MapViewer mapViewer = (MapViewer) viewer;
        mapViewer.initComponents();

        mapModel = mapViewer.getMapModel();

        streamerViewMainPanel.add(mapViewer, CENTER);

        initKeyActionsHandler();
        initCancelHandler();
        initFocusHandling();
    }

    @Override
    public String getStatus() {
        return mapModel.getSelectedIndexes().isEmpty() ?
            translator.translate(STATUS_MAP_VIEW, mapModel.size()) :
            translator.translate(STATUS_MAP_VIEW_SELECTION, mapModel.getSelectedIndexes().size(), mapModel.size());
    }

    @Override
    public String getName() {
        return MAP_VIEWER;
    }

    @Override
    protected long getItemsCount() {
        return mapModel.size();
    }

    @Override
    public GpxPoint getCurrentItem() {
        return mapModel.getCurrentItem();
    }

    @Override
    public List<GpxPoint> getSelectedItems() {
        return mapModel.getSelectedItems();
    }

    @Override
    public LoadWorkerModel<GpxPoint> getLoadWorkerModel() {
        return mapModel;
    }

    @Override
    protected Viewer<GpxPoint> createViewer() {
        return new MapViewer();
    }
}
