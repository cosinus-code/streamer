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
package org.cosinus.strim.ui.action.execute.compute;

import lombok.Getter;
import org.cosinus.strim.api.Streamer;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.ui.Refreshable;
import org.cosinus.swing.worker.WorkerModel;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.Arrays.asList;
import static org.cosinus.strim.ui.action.ComputeStreamerSizeAction.COMPUTE_STREAMER_SIZE_ACTION_ID;
import static org.cosinus.swing.context.ApplicationContextInjector.injectContext;

/**
 * Model for computing a streamer size
 */
public class ComputeStreamerSizeModel implements ActionModel, WorkerModel<Void> {

    @Getter
    private final Streamer<?> streamer;

    private final Set<Refreshable> streamerSizeListeners;

    public ComputeStreamerSizeModel(final Streamer<?> streamer) {
        injectContext(this);
        this.streamer = streamer;
        this.streamerSizeListeners = new HashSet<>();
    }

    @Override
    public void update(List<Void> items) {
        streamerSizeListeners.forEach(Refreshable::refresh);
    }

    public void registerListeners(Refreshable... componentListeners) {
        streamerSizeListeners.addAll(asList(componentListeners));
    }

    @Override
    public String getExecutionId() {
        return streamer.getId();
    }

    @Override
    public String getActionId() {
        return COMPUTE_STREAMER_SIZE_ACTION_ID;
    }
}
