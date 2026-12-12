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

package org.cosinus.strim.ui.dialog;

import lombok.Getter;
import org.cosinus.strim.api.Streamer;
import org.cosinus.strim.ui.action.execute.copy.CopyProgressModel;
import org.cosinus.swing.form.Panel;
import org.cosinus.swing.form.control.Label;
import org.cosinus.swing.form.control.NoBorderButton;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.image.icon.IconInitializer;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.window.Dialog;
import org.cosinus.swing.worker.Worker;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static java.awt.BorderLayout.CENTER;
import static java.awt.BorderLayout.EAST;
import static java.awt.FlowLayout.RIGHT;
import static java.awt.event.KeyEvent.VK_ESCAPE;
import static java.lang.Math.clamp;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static javax.swing.BorderFactory.createEmptyBorder;
import static javax.swing.Box.createHorizontalStrut;
import static javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW;
import static javax.swing.KeyStroke.getKeyStroke;
import static javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER;
import static javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED;
import static org.cosinus.swing.border.Borders.emptyBorder;
import static org.cosinus.swing.image.icon.IconProvider.ICON_CLOSE;
import static org.cosinus.swing.image.icon.IconProvider.ICON_PAUSE;
import static org.cosinus.swing.image.icon.IconProvider.ICON_RESUME;

/**
 * Non-modal dialog, docked in the bottom-left corner of the main application frame, above an anchor component
 * (the application status bar), which lists the running copy workers.
 * <p>
 * For every worker it shows the name of the file currently copied to (left aligned),
 * the percentage done of the copy (with the copy speed and the remaining time in its tooltip),
 * with a pause/resume button and a stop button (right aligned).
 * <p>
 * The dialog is refreshed on every progress event of the copy workers:
 * the file names are updated, the started workers are added and the finished workers are removed.
 * It stays docked when the main frame is moved or resized.
 * <p>
 * The dialog is sized to its rows: as wide as the longest file name (between a minimum width
 * and the width of the anchor, the longer names being truncated) and as high as all the rows,
 * with a vertical scroll bar only above a maximum height.
 */
public class CopyWorkersDialog extends Dialog<Void> {

    public static final String WORKERS_TITLE_KEY = "form_copy_workers";

    public static final String STOP_WORKER_KEY = "form_copy_cancel";

    public static final String PAUSE_WORKER_KEY = "form_copy_pause";

    public static final String RESUME_WORKER_KEY = "form_copy_resume";

    public static final String WORKER_SPEED_KEY = "form_copy_overall_speed";

    /**
     * The widest percentage text, which gives the width of the percentage column
     */
    public static final String MAX_PERCENT_TEXT = "100%";

    public static final int MIN_DIALOG_WIDTH = 400;

    public static final int MAX_DIALOG_WIDTH = 800;

    public static final int MAX_DIALOG_HEIGHT = 300;

    private final Translator translator;

    private final IconInitializer iconInitializer;

    private final FormatHandler formatHandler;

    private final Supplier<List<Worker<?, ?, ?>>> runningWorkers;

    private final Runnable workerPauseListener;

    private final Component anchor;

    private final Map<Worker<?, ?, ?>, WorkerRow> workerRows = new LinkedHashMap<>();

    private final JPanel rowsPanel;

    private final ComponentListener dockListener;

    /**
     * @param owner               the main application frame
     * @param anchor              the component above which the dialog is docked
     * @param translator          the translator
     * @param iconInitializer     the icon initializer of the buttons
     * @param formatHandler       the format handler of the copy speed and remaining time
     * @param runningWorkers      the supplier of the running copy workers
     * @param workerPauseListener called after a worker is paused or resumed from this dialog
     */
    public CopyWorkersDialog(final Window owner,
                             final Component anchor,
                             final Translator translator,
                             final IconInitializer iconInitializer,
                             final FormatHandler formatHandler,
                             final Supplier<List<Worker<?, ?, ?>>> runningWorkers,
                             final Runnable workerPauseListener) {
        super(owner, translator.translate(WORKERS_TITLE_KEY), false);
        this.anchor = anchor;
        this.translator = translator;
        this.iconInitializer = iconInitializer;
        this.formatHandler = formatHandler;
        this.runningWorkers = runningWorkers;
        this.workerPauseListener = workerPauseListener;

        rowsPanel = new RowsPanel();
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.Y_AXIS));
        rowsPanel.setBorder(emptyBorder(5, 5, 5, 5));

        JScrollPane scrollPane = new JScrollPane(rowsPanel, VERTICAL_SCROLLBAR_AS_NEEDED, HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setBorder(createEmptyBorder());
        getContentPane().add(scrollPane, CENTER);

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        getRootPane().registerKeyboardAction(event -> dispose(), getKeyStroke(VK_ESCAPE, 0), WHEN_IN_FOCUSED_WINDOW);

        dockListener = new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                dock();
            }

            @Override
            public void componentResized(ComponentEvent e) {
                dock();
            }
        };
        if (owner != null) {
            owner.addComponentListener(dockListener);
        }

        refreshWorkers();
    }

    /**
     * Show the dialog docked in the bottom-left corner of the main frame.
     */
    public void showDocked() {
        dock();
        setVisible(true);
    }

    @Override
    public void dispose() {
        if (getOwner() != null) {
            getOwner().removeComponentListener(dockListener);
        }
        super.dispose();
    }

    /**
     * Synchronize the list with the running workers:
     * add the started workers, remove the finished ones and update the file names and the pause buttons.
     */
    public void refreshWorkers() {
        List<Worker<?, ?, ?>> workers = runningWorkers.get();

        boolean changed = workerRows.keySet().removeIf(worker -> !workers.contains(worker));
        for (Worker<?, ?, ?> worker : workers) {
            if (!workerRows.containsKey(worker)) {
                WorkerRow row = new WorkerRow(worker);
                // the rows are not part of a form, so their buttons are styled here (no borders)
                row.triggerFormUpdate();
                workerRows.put(worker, row);
                changed = true;
            }
        }
        workerRows.values().forEach(WorkerRow::update);

        if (changed) {
            rowsPanel.removeAll();
            workerRows.values().forEach(rowsPanel::add);
            rowsPanel.revalidate();
            rowsPanel.repaint();
            if (isVisible()) {
                dock();
            }
        }
    }

    /**
     * Size the dialog to its rows and place its bottom-left corner on the top-left corner of the anchor.
     */
    void dock() {
        pack();
        int maxWidth = anchor != null && anchor.getWidth() > 0 ?
            max(MIN_DIALOG_WIDTH, anchor.getWidth()) :
            MAX_DIALOG_WIDTH;
        setSize(clamp(getWidth(), MIN_DIALOG_WIDTH, maxWidth), min(getHeight(), MAX_DIALOG_HEIGHT));
        validate();
        if (anchor != null && anchor.isShowing()) {
            Point anchorLocation = anchor.getLocationOnScreen();
            setLocation(anchorLocation.x, anchorLocation.y - getHeight());
        }
    }

    /**
     * @return the listed workers, in the order they are shown
     */
    public List<Worker<?, ?, ?>> getListedWorkers() {
        return List.copyOf(workerRows.keySet());
    }

    /**
     * @param worker the worker
     * @return the row of the worker, or null if it is not listed
     */
    public WorkerRow getWorkerRow(Worker<?, ?, ?> worker) {
        return workerRows.get(worker);
    }

    /**
     * The panel of the rows, which follows the width of the scroll pane,
     * so that there is no horizontal scroll bar and the long file names are truncated.
     */
    private static class RowsPanel extends Panel implements Scrollable {

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return getComponentCount() > 0 ? getComponent(0).getHeight() : 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * A worker row: the name of the file currently copied to, left aligned,
     * then the percentage done of the copy, in a column of fixed width so that it is aligned in all the rows,
     * and the pause/resume and stop buttons, right aligned.
     */
    public class WorkerRow extends Panel {

        private final Worker<?, ?, ?> worker;

        @Getter
        JLabel fileLabel;

        @Getter
        JLabel percentLabel;

        @Getter
        NoBorderButton pauseButton;

        @Getter
        NoBorderButton stopButton;

        Boolean shownPaused;

        WorkerRow(final Worker<?, ?, ?> worker) {
            super(new BorderLayout(5, 0));
            this.worker = worker;
            initComponents();
        }

        @Override
        public void initComponents() {
            fileLabel = new Label();
            fileLabel.setMinimumSize(new Dimension(0, 0));

            percentLabel = new Label() {
                /**
                 * @return the size of the widest percentage, the same in all the rows
                 */
                @Override
                public Dimension getPreferredSize() {
                    Insets insets = getInsets();
                    FontMetrics fontMetrics = getFontMetrics(getFont());
                    return new Dimension(
                        fontMetrics.stringWidth(MAX_PERCENT_TEXT) + insets.left + insets.right,
                        super.getPreferredSize().height);
                }
            };
            percentLabel.setHorizontalAlignment(SwingConstants.RIGHT);

            pauseButton = new NoBorderButton();
            pauseButton.setFocusable(false);
            pauseButton.addAction(this::togglePause);

            stopButton = new NoBorderButton();
            stopButton.setIconName(ICON_CLOSE);
            stopButton.setFocusable(false);
            stopButton.setToolTipText(translator.translate(STOP_WORKER_KEY));
            stopButton.addAction(worker::cancel);
            iconInitializer.updateIcon(stopButton);

            JPanel buttonsPanel = new JPanel(new FlowLayout(RIGHT, 0, 0));
            buttonsPanel.add(percentLabel);
            buttonsPanel.add(createHorizontalStrut(5));
            buttonsPanel.add(pauseButton);
            buttonsPanel.add(stopButton);

            add(fileLabel, CENTER);
            add(buttonsPanel, EAST);
        }

        private void togglePause() {
            worker.setPaused(!worker.isPaused());
            update();
            workerPauseListener.run();
        }

        /**
         * @param progressModel the progress of the copy
         * @return the copy speed and the remaining time,
         * or null while the copy is preparing, its speed is unknown or it is paused
         */
        private String getSpeedText(CopyProgressModel<?, ?> progressModel) {
            return progressModel.isIndeterminate() || progressModel.getSpeed() <= 0 || worker.isPaused() ?
                null :
                translator.translate(WORKER_SPEED_KEY,
                    formatHandler.formatMemorySize(progressModel.getSpeed()),
                    formatHandler.formatTime(progressModel.getRemainingTime()));
        }

        void update() {
            CopyProgressModel<?, ?> progressModel = (CopyProgressModel<?, ?>) worker.getProgressModel();
            Streamer<?> target = progressModel.getTarget();
            fileLabel.setText(target != null ?
                target.getName() :
                translator.translate("action_preparing", progressModel.getTotalItems()));
            fileLabel.setToolTipText(target != null ? target.getPath().toString() : null);
            percentLabel.setText(progressModel.isIndeterminate() ? "" : progressModel.getProgressPercent() + "%");
            percentLabel.setToolTipText(getSpeedText(progressModel));

            boolean paused = worker.isPaused();
            if (shownPaused == null || shownPaused != paused) {
                shownPaused = paused;
                pauseButton.setIconName(paused ? ICON_RESUME : ICON_PAUSE);
                pauseButton.setToolTipText(translator.translate(paused ? RESUME_WORKER_KEY : PAUSE_WORKER_KEY));
                iconInitializer.updateIcon(pauseButton);
            }
        }
    }
}
