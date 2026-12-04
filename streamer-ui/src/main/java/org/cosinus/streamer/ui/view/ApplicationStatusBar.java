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

package org.cosinus.streamer.ui.view;

import org.cosinus.stream.swing.ExtendedContainer;
import org.cosinus.streamer.ui.action.execute.copy.CopyProgressModel;
import org.cosinus.streamer.ui.dialog.CopyWorkersDialog;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.form.Panel;
import org.cosinus.swing.form.ProgressBar;
import org.cosinus.swing.form.control.NoBorderButton;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.image.icon.IconInitializer;
import org.cosinus.swing.progress.ProgressListener;
import org.cosinus.swing.progress.ProgressModel;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.cosinus.swing.worker.Worker;
import org.cosinus.swing.worker.WorkerExecutor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static java.awt.BorderLayout.CENTER;
import static java.awt.BorderLayout.EAST;
import static java.awt.BorderLayout.WEST;
import static java.awt.FlowLayout.RIGHT;
import static javax.swing.SwingUtilities.getWindowAncestor;
import static org.cosinus.swing.image.icon.IconProvider.ICON_CLOSE;
import static org.cosinus.swing.image.icon.IconProvider.ICON_EJECT;
import static org.cosinus.swing.image.icon.IconProvider.ICON_PAUSE;
import static org.cosinus.swing.image.icon.IconProvider.ICON_RESUME;

/**
 * The application status bar, placed at the bottom of the main application frame,
 * stretched on the whole width of the frame.
 * <p>
 * It shows the overall progress of the running copy workers (copy, move, pack...),
 * with a pause button which pauses (or resumes) all of them and a stop button which cancels all of them.
 * <p>
 * On the left of the progress bar, an eject button shows (or hides) the {@link CopyWorkersDialog},
 * docked above the status bar, which lists the running copies, each one with its own pause and stop buttons.
 * <p>
 * It is registered as progress listener of the copy workers.
 * On each progress event, the overall progress is computed from the progress models
 * of the running workers of all the worker executors.
 * Only the workers with a {@link CopyProgressModel} are taken into account.
 * <p>
 * The finished copies are counted as fully done until all the copies are finished,
 * so that the overall progress does not go back when one of them finishes.
 */
@Component
public class ApplicationStatusBar extends Panel implements ProgressListener<ProgressModel>, ExtendedContainer {

    public static final String STOP_PROGRESS_KEY = "form_copy_cancel";

    public static final String PAUSE_PROGRESS_KEY = "form_copy_pause";

    public static final String RESUME_PROGRESS_KEY = "form_copy_resume";

    public static final String PROGRESS_SPEED_KEY = "form_copy_overall_speed";

    public static final String SHOW_WORKERS_KEY = "form_copy_show_workers";

    private final Translator translator;

    private final ApplicationUIHandler uiHandler;

    private final IconInitializer iconInitializer;

    private final FormatHandler formatHandler;

    private final ActionExecutors actionExecutors;

    /**
     * The progress models of the copies finished while other copies are still running.
     * <p>
     * They are kept because the finished workers are removed from their executors.
     */
    private final List<ProgressModel> finishedProgresses = new CopyOnWriteArrayList<>();

    private ProgressBar progressBar;

    private NoBorderButton workersButton;

    private NoBorderButton pauseButton;

    private NoBorderButton stopButton;

    /**
     * True while all the running copies are paused: the progress bar is disabled and the pause button resumes them.
     */
    private boolean progressPaused;

    /**
     * True after all the copies were paused with the pause button of the status bar,
     * so that the copies started meanwhile will start also those paused.
     * <p>
     * It is not set when the copies are paused one by one from the workers dialog,
     * and it is reset when a copy is resumed.
     */
    private boolean pauseStartedProgresses;

    private Panel progressPanel;

    private CopyWorkersDialog workersDialog;

    /**
     * @param actionExecutors the action executors, lazy because the copy executors depend on this status bar
     */
    public ApplicationStatusBar(final Translator translator,
                                final ApplicationUIHandler uiHandler,
                                final IconInitializer iconInitializer,
                                final FormatHandler formatHandler,
                                @Lazy final ActionExecutors actionExecutors) {
        this.translator = translator;
        this.uiHandler = uiHandler;
        this.iconInitializer = iconInitializer;
        this.formatHandler = formatHandler;
        this.actionExecutors = actionExecutors;
    }

    @Override
    public void initComponents() {
        // the components are initialized again when the application frame is reloaded
        boolean reinitialized = progressBar != null;

        progressBar = new ProgressBar();
        progressBar.setStringPainted(uiHandler.isProgressTextAllowed());
        progressBar.setString("");

        workersButton = new NoBorderButton();
        workersButton.setIconName(ICON_EJECT);
        workersButton.setToolTipText(translator.translate(SHOW_WORKERS_KEY));
        workersButton.setFocusable(false);
        workersButton.addAction(this::toggleWorkersDialog);

        pauseButton = new NoBorderButton();
        pauseButton.setIconName(ICON_PAUSE);
        pauseButton.setToolTipText(translator.translate(PAUSE_PROGRESS_KEY));
        pauseButton.setFocusable(false);
        pauseButton.addAction(this::togglePauseAllProgresses);

        stopButton = new NoBorderButton();
        stopButton.setIconName(ICON_CLOSE);
        stopButton.setFocusable(false);
        stopButton.setToolTipText(translator.translate(STOP_PROGRESS_KEY));
        stopButton.addAction(this::stopAllProgresses);

        Panel buttonsPanel = new Panel(new FlowLayout(RIGHT, 0, 0));
        buttonsPanel.add(pauseButton);
        buttonsPanel.add(stopButton);

        progressPanel = new Panel(new BorderLayout());
        progressPanel.add(workersButton, WEST);
        progressPanel.add(progressBar, CENTER);
        progressPanel.add(buttonsPanel, EAST);
        progressPanel.setVisible(false);

        setLayout(new BorderLayout());
        removeAll();
        add(progressPanel, CENTER);

        updatePauseButton();
        if (reinitialized) {
            restoreProgress();
        }
    }

    /**
     * After the components are re-initialized (e.g. the application frame is reloaded on preferences change),
     * show again the progress of the running copies, if any.
     * <p>
     * The workers dialog is closed, since it was created with the previous look-and-feel.
     */
    private void restoreProgress() {
        closeWorkersDialog();
        if (getRunningCopyWorkers().isEmpty()) {
            finishedProgresses.clear();
            pauseStartedProgresses = false;
            setProgressPaused(false);
        } else {
            updateProgressPaused();
            refreshProgress();
        }
        revalidate();
        repaint();
    }

    @Override
    public void translate() {
        super.translate();
        if (workersButton != null) {
            workersButton.setToolTipText(translator.translate(SHOW_WORKERS_KEY));
        }
        if (stopButton != null) {
            stopButton.setToolTipText(translator.translate(STOP_PROGRESS_KEY));
        }
        if (pauseButton != null) {
            updatePauseButton();
        }
    }

    private void updatePauseButton() {
        pauseButton.setIconName(progressPaused ? ICON_RESUME : ICON_PAUSE);
        pauseButton.setToolTipText(translator.translate(progressPaused ? RESUME_PROGRESS_KEY : PAUSE_PROGRESS_KEY));
        iconInitializer.updateIcon(pauseButton);
    }

    @Override
    public void progressStarted(ProgressModel progressModel) {
        if (isCopyProgress(progressModel)) {
            if (pauseStartedProgresses) {
                // a copy started while all the copies are paused from the status bar starts paused too
                getRunningCopyWorkers()
                    .stream()
                    .filter(worker -> worker.getProgressModel() == progressModel)
                    .forEach(worker -> worker.setPaused(true));
            }
            updateProgressPaused();
            refreshProgress();
        }
    }

    @Override
    public void progressUpdated(ProgressModel progressModel) {
        if (isCopyProgress(progressModel)) {
            refreshProgress();
        }
    }

    /**
     * When a copy is finished, it is kept as fully done in the overall progress,
     * or the progress is hidden if no other copy is still running.
     * <p>
     * The finished worker is still in its executor at this point, but it is done.
     */
    @Override
    public void progressFinished(ProgressModel progressModel) {
        if (isCopyProgress(progressModel)) {
            if (getRunningCopyWorkers().isEmpty()) {
                hideProgress();
            } else {
                finishedProgresses.add(progressModel);
                updateProgressPaused();
                refreshProgress();
            }
        }
    }

    /**
     * Cancel all the running copy workers.
     */
    public void stopAllProgresses() {
        getRunningCopyWorkers()
            .forEach(Worker::cancel);
        hideProgress();
    }

    /**
     * Pause all the running copy workers, or resume them if they are all paused.
     * <p>
     * After pausing, the copies started meanwhile start paused too, until the copies are resumed.
     */
    public void togglePauseAllProgresses() {
        boolean pause = !progressPaused;
        pauseStartedProgresses = pause;
        getRunningCopyWorkers()
            .forEach(worker -> worker.setPaused(pause));
        setProgressPaused(pause);
        refreshWorkersDialog();
    }

    /**
     * Show the dialog with the running copies, docked above the status bar, or hide it if it is shown.
     */
    public void toggleWorkersDialog() {
        if (isWorkersDialogShown()) {
            closeWorkersDialog();
        } else {
            workersDialog = new CopyWorkersDialog(
                getWindowAncestor(this),
                this,
                translator,
                iconInitializer,
                formatHandler,
                this::getRunningCopyWorkers,
                this::updatePausedFromWorkers);
            workersDialog.showDocked();
        }
    }

    public boolean isWorkersDialogShown() {
        return workersDialog != null && workersDialog.isDisplayable();
    }

    private void refreshWorkersDialog() {
        if (isWorkersDialogShown()) {
            workersDialog.refreshWorkers();
        }
    }

    private void closeWorkersDialog() {
        if (workersDialog != null) {
            workersDialog.dispose();
            workersDialog = null;
        }
    }

    /**
     * After a copy is paused or resumed from the workers dialog,
     * the progress is shown as paused only if all the running copies are paused.
     * <p>
     * Pausing a copy from the dialog does not pause the copies started later,
     * even if all the running copies are paused.
     */
    private void updatePausedFromWorkers() {
        updateProgressPaused();
        if (!progressPaused) {
            pauseStartedProgresses = false;
        }
        refreshProgress();
    }

    /**
     * Show the progress as paused only if all the running copies are paused.
     */
    private void updateProgressPaused() {
        List<Worker<?, ?, ?>> workers = getRunningCopyWorkers();
        setProgressPaused(!workers.isEmpty() && workers.stream().allMatch(Worker::isPaused));
    }

    private void setProgressPaused(boolean progressPaused) {
        this.progressPaused = progressPaused;
        progressBar.setEnabled(!progressPaused);
        updatePauseButton();
    }

    private boolean isCopyProgress(ProgressModel progressModel) {
        return progressModel instanceof CopyProgressModel;
    }

    /**
     * Get the running copy workers of all the worker executors:
     * the workers which are not done and have a {@link CopyProgressModel}.
     *
     * @return the running copy workers
     */
    List<Worker<?, ?, ?>> getRunningCopyWorkers() {
        return actionExecutors.getActionExecutors()
            .stream()
            .filter(WorkerExecutor.class::isInstance)
            .map(executor -> (WorkerExecutor<?, ?>) executor)
            .<Worker<?, ?, ?>>flatMap(executor -> executor.getWorkers().stream())
            .filter(worker -> !worker.isDone())
            .filter(worker -> isCopyProgress(worker.getProgressModel()))
            .toList();
    }

    /**
     * Show the overall progress of all the running copy workers in the status bar.
     * <p>
     * The overall progress is indeterminate while nothing was done yet.
     * The finished copies are counted as fully done.
     * <p>
     * The overall speed is the sum of the speeds of the running copies,
     * which run in parallel, and the remaining time is estimated from it.
     */
    private void refreshProgress() {
        refreshWorkersDialog();
        showProgress(Stream.concat(
                getRunningCopyWorkers()
                    .stream()
                    .<ProgressModel>map(Worker::getProgressModel),
                finishedProgresses
                    .stream()
                    .map(ProgressModel::finished))
            .reduce(new ProgressModel(), ProgressModel::combine));
    }

    /**
     * Show a progress in the status bar.
     * <p>
     * The progress is indeterminate while nothing was done yet or the total progress size is unknown.
     * The tooltip shows the speed and the remaining time, if the speed is known and the progress is not paused.
     *
     * @param progressModel the progress to show
     */
    private void showProgress(ProgressModel progressModel) {
        boolean indeterminate = progressModel.isIndeterminate();
        progressBar.setIndeterminate(indeterminate);
        progressBar.setValue(indeterminate ? 0 : progressModel.getProgressPercent());
        String progressText = indeterminate ? null : progressModel.getProgressPercent() + "%";
        progressBar.setString(progressText != null ? progressText : "");
        progressBar.setToolTipText(progressText == null || progressModel.getSpeed() <= 0 || progressPaused ?
            progressText :
            progressText + " - " + translator.translate(PROGRESS_SPEED_KEY,
                formatHandler.formatMemorySize(progressModel.getSpeed()),
                formatHandler.formatTime(progressModel.getRemainingTime())));
        if (!progressPanel.isVisible()) {
            progressPanel.setVisible(true);
            revalidate();
            repaint();
        }
    }

    /**
     * Hide the progress from the status bar.
     */
    private void hideProgress() {
        closeWorkersDialog();
        finishedProgresses.clear();
        progressBar.setIndeterminate(false);
        progressBar.setValue(0);
        progressBar.setString("");
        progressBar.setToolTipText(null);
        pauseStartedProgresses = false;
        setProgressPaused(false);
        progressPanel.setVisible(false);
        revalidate();
        repaint();
    }

    @Override
    public void updateForm() {
        super.updateForm();
        if (isWorkersDialogShown()) {
            workersDialog.updateForm();
        }
    }

    @Override
    public Stream<java.awt.Component> streamAdditionalContainers() {
        return Stream.of(workersDialog);
    }
}
