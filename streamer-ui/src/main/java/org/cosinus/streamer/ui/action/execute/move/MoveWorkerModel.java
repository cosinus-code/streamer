/*
 *
 *  * Copyright 2024 Cosinus Software
 *  *
 *  * Licensed under the Apache License, Version 2.0 (the "License");
 *  * you may not use this file except in compliance with the License.
 *  * You may obtain a copy of the License at
 *  *
 *  *     http://www.apache.org/licenses/LICENSE-2.0
 *  *
 *  * Unless required by applicable law or agreed to in writing, software
 *  * distributed under the License is distributed on an "AS IS" BASIS,
 *  * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  * See the License for the specific language governing permissions and
 *  * limitations under the License.
 *
 *
 */

package org.cosinus.streamer.ui.action.execute.move;

import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.ui.action.execute.copy.CopyWorkerModel;
import org.cosinus.swing.worker.WorkerModel;

import java.util.List;

public class MoveWorkerModel<S extends Streamer<?>, T extends Streamer<?>>
    extends CopyWorkerModel<S, T> {

    /**
     * The worker model of the source view, updated with the deleted items.
     * It is replaced when the source view is replaced (e.g. when the view is recreated).
     */
    private volatile WorkerModel<S> deleteWorkerModel;

    public MoveWorkerModel(final WorkerModel copyWorkerModel,
                           final WorkerModel deleteWorkerModel) {
        super(copyWorkerModel);
        this.deleteWorkerModel = deleteWorkerModel;
    }

    /**
     * Set the worker model of the source view to update with the deleted items.
     *
     * @param deleteWorkerModel the worker model of the source view
     */
    public void setDeleteWorkerModel(final WorkerModel deleteWorkerModel) {
        this.deleteWorkerModel = deleteWorkerModel;
    }

    public void updateDeletedItems(List<S> deletedItems) {
        WorkerModel<S> deleteWorkerModel = this.deleteWorkerModel;
        if (deleteWorkerModel != null) {
            deleteWorkerModel.update(deletedItems);
        }
    }
}
