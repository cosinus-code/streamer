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
package org.cosinus.strim.ui.view.table.details;

import org.cosinus.strim.api.Streamable;
import org.cosinus.strim.ui.view.table.DataTableModel;

public class DetailsTableModel<T extends Streamable> extends DataTableModel<T> {

    @Override
    public int getRowCount() {
        return viewItems.size();
    }

    @Override
    public int getColumnCount() {
        return 1;
    }

    @Override
    public int getRowForIndex(int index) {
        return index;
    }

    @Override
    public int getColumnForIndex(int index) {
        return -1;
    }

    @Override
    public int getIndex(int row, int column) {
        return row;
    }

    @Override
    public void translate() {
    }
}
