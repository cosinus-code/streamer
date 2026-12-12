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

package org.cosinus.strim.ui.action;

import org.cosinus.swing.action.execute.ActionModel;

import static org.cosinus.strim.ui.action.ChangeViewAction.CHANGE_VIEW_ACTION_ID;

public record ChangeViewActionModel(String viewName) implements ActionModel {

    @Override
    public String getExecutionId() {
        return CHANGE_VIEW_ACTION_ID;
    }

    @Override
    public String getActionId() {
        return CHANGE_VIEW_ACTION_ID;
    }
}
