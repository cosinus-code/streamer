/*
 * Copyright 2025 Cosinus Software
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.cosinus.streamer.ui.view.table.details;

import org.cosinus.streamer.api.Streamable;
import org.cosinus.streamer.ui.view.ViewItem;
import org.cosinus.streamer.ui.view.table.TableCellRenderer;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.form.Panel;
import org.cosinus.swing.form.ProgressBar;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.icon.IconSize;
import org.cosinus.swing.text.HtmlText;
import org.springframework.beans.factory.annotation.Autowired;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.util.Objects;

import static java.lang.Math.clamp;
import static java.util.Optional.ofNullable;
import static java.util.function.Predicate.not;
import static org.cosinus.swing.border.Borders.emptyBorder;
import static org.cosinus.swing.icon.IconSize.X16;
import static org.cosinus.swing.icon.IconSize.X32;

public class DetailsCellRenderer extends TableCellRenderer<DetailsTable<?>> {

    public static final IconSize ICON_SIZE = X32;

    public static final int ROW_HEIGHT = 3 * X16.getSize();

    public static final int CELL_HORIZONTAL_MARGIN = 3;

    public static final int PROGRESS_BAR_HEIGHT = 4;

    /**
     * The progress bar height in Nimbus look-and-feel,
     * which paints nothing for a progress bar lower than 6 pixels.
     */
    public static final int NIMBUS_PROGRESS_BAR_HEIGHT = 8;

    public static final int PROGRESS_BAR_BOTTOM_MARGIN = 2;

    public static final Border CELL_BORDER = emptyBorder(0, CELL_HORIZONTAL_MARGIN, 0, CELL_HORIZONTAL_MARGIN);

    public static final int PROGRESS_MAXIMUM = 100;

    @Autowired
    protected FormatHandler formatHandler;

    @Autowired(required = false)
    protected ActionExecutors actionExecutors;

    private final Panel cellPanel;

    private final JLabel iconLabel;

    private final ProgressBar progressBar;

    public DetailsCellRenderer() {
        progressBar = new ProgressBar(0, PROGRESS_MAXIMUM);
        progressBar.setPreferredSize(new Dimension(0, getProgressBarHeight()));
        progressBar.setBorderPainted(false);

        iconLabel = new JLabel();
        iconLabel.setVerticalAlignment(SwingConstants.CENTER);
        iconLabel.setBorder(emptyBorder(2, 0, 0, getIconTextGap()));

        Panel textPanel = new Panel(new BorderLayout());
        textPanel.setOpaque(false);
        textPanel.setBorder(emptyBorder(0, 0, PROGRESS_BAR_BOTTOM_MARGIN, 0));
        textPanel.add(this, BorderLayout.CENTER);
        textPanel.add(progressBar, BorderLayout.SOUTH);

        cellPanel = new Panel(new BorderLayout());
        cellPanel.setOpaque(true);
        cellPanel.setBorder(CELL_BORDER);
        cellPanel.add(iconLabel, BorderLayout.WEST);
        cellPanel.add(textPanel, BorderLayout.CENTER);
    }

    @Override
    public Component getCellComponent(JLabel label,
                                      DetailsTable<?> table,
                                      ViewItem item,
                                      boolean isSelected,
                                      int row,
                                      int column) {

        setBorder(null);
        // the look-and-feel can change while the renderer is in use
        updateProgressBarHeight();

        ofNullable(item)
            .filter(ViewItem::isTopItem)
            .flatMap(i -> getUpIcon(ICON_SIZE))
            .or(() -> getIcon(ICON_SIZE, item))
            .ifPresent(label::setIcon);

        ofNullable(item)
            .map(Objects::toString)
            .ifPresent(label::setText);

        label.setText(new HtmlText() {
            @Override
            public String getHtml() {
                return htmlText(wrappedHtml(
                    formatHandler.formatTextForLabel(table, boldText(label.getText())),
                    formatHandler.formatTextForLabel(table,
                        ofNullable(item)
                            .filter(not(ViewItem::isTopItem))
                            .map(ViewItem::getDescription)
                            .orElse(""))));
            }
        }.getHtml());

        iconLabel.setIcon(label.getIcon());
        label.setIcon(null);

        progressBar.setVisible(isProgressVisible(item));
        ofNullable(item)
            .map(ViewItem::getStreamable)
            .map(this::getProgress)
            .ifPresent(progressBar::setValue);
        cellPanel.setBackground(label.getBackground());

        return cellPanel;
    }

    /**
     * Get the progress bar height for the current look-and-feel.
     *
     * @return the progress bar height
     */
    protected int getProgressBarHeight() {
        return uiHandler != null && uiHandler.isLookAndFeelNimbus() ?
            NIMBUS_PROGRESS_BAR_HEIGHT :
            PROGRESS_BAR_HEIGHT;
    }

    private void updateProgressBarHeight() {
        int progressBarHeight = getProgressBarHeight();
        if (progressBar.getPreferredSize().height != progressBarHeight) {
            progressBar.setPreferredSize(new Dimension(0, progressBarHeight));
        }
    }

    /**
     * Check if the progress bar is visible for an item: only for a file whose copy is not finished,
     * i.e. its size is still lower than its full size.
     *
     * @param item the item
     * @return true if the progress bar is visible
     */
    static boolean isProgressVisible(ViewItem item) {
        return ofNullable(item)
            .filter(not(ViewItem::isTopItem))
            .filter(not(ViewItem::isParent))
            .map(ViewItem::getStreamable)
            .filter(streamable -> streamable.getSize() < streamable.getFullSize())
            .isPresent();
    }

    /**
     * Get the progress of the size of a streamable relative to its full size.
     *
     * @param streamable the streamable
     * @return the progress, from 0 to {@link #PROGRESS_MAXIMUM}; complete if the full size is unknown
     */
    private int getProgress(Streamable streamable) {
        long fullSize = streamable.getFullSize();
        if (fullSize <= 0) {
            return PROGRESS_MAXIMUM;
        }
        long size = clamp(streamable.getSize(), 0, fullSize);
        return (int) (size * PROGRESS_MAXIMUM / fullSize);
    }
}
