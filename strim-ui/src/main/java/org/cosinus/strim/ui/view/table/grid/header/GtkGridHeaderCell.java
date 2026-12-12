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
package org.cosinus.strim.ui.view.table.grid.header;

import org.cosinus.swing.color.Colors;

import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;

import static java.awt.Font.BOLD;
import static java.util.Optional.ofNullable;
import static org.cosinus.swing.border.Borders.emptyBorder;

public class GtkGridHeaderCell extends GridHeaderCell {

    @Override
    protected void customizeCellRenderer(int columnIndex) {
        super.customizeCellRenderer(columnIndex);
        if (over) {
            ofNullable(getBackground())
                .map(Colors::getLighterColor)
                .ifPresent(this::setBackground);
        }
        ofNullable(getFont())
            .map(font -> font.deriveFont(BOLD))
            .ifPresent(this::setFont);
    }

    @Override
    public Border createHeaderCellBorder(int columnIndex) {
        return new CompoundBorder(
            uiHandler.getBorder("TitledBorder.border"),
            emptyBorder(5, 5, 5, 2));
    }
}
