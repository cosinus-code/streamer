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

import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.ui.action.execute.copy.CopyProgressModel;
import org.cosinus.streamer.ui.dialog.CopyWorkersDialog;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.context.ApplicationContextInjector;
import org.cosinus.swing.error.ErrorHandler;
import org.cosinus.swing.worker.WorkerProperties;
import org.cosinus.swing.form.Panel;
import org.cosinus.swing.form.ProgressBar;
import org.cosinus.swing.form.control.NoBorderButton;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.icon.IconHolder;
import org.cosinus.swing.image.icon.IconInitializer;
import org.cosinus.swing.progress.ProgressModel;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.cosinus.swing.worker.Worker;
import org.cosinus.swing.worker.WorkerExecutor;
import org.cosinus.swing.worker.WorkerModel;
import org.cosinus.swing.window.WindowSettings;
import org.cosinus.swing.window.WindowSettingsHandler;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.awt.*;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static java.awt.BorderLayout.CENTER;
import static java.awt.BorderLayout.WEST;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.stream.Collectors.joining;
import static org.cosinus.streamer.ui.view.ApplicationStatusBar.PROGRESS_SPEED_KEY;
import static org.cosinus.streamer.ui.view.ApplicationStatusBar.RESUME_PROGRESS_KEY;
import static org.cosinus.streamer.ui.view.ApplicationStatusBar.SHOW_WORKERS_KEY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

/**
 * The application status bar shows the overall progress of the running copy workers:
 * the sum of their progress done over the sum of their total progress size.
 * <p>
 * The copy workers are taken from the worker executors,
 * only the workers with a {@link CopyProgressModel} being taken into account.
 * A finished copy is counted as fully done until all the copies are finished, when the progress is hidden.
 * <p>
 * The tooltip also shows the overall speed (the sum of the speeds of the running copies)
 * and the remaining time estimated from it.
 * <p>
 * The eject button, on the left of the progress bar, shows (or hides) the dialog with the running copies,
 * which follows the copies started and finished, and from which a single copy can be paused.
 * The tests of the shown dialog need a display.
 * Its buttons are styled with the {@link ApplicationUIHandler} injected through the static application context,
 * so a minimal context is created, with the beans used by the status bar and by the test workers.
 * <p>
 * The test workers are not started: the progress events are sent to the status bar by the test,
 * and a worker is finished by running it synchronously.
 */
public class ApplicationStatusBarTest {

    private static final long KILO = 1024;

    private final FormatHandler formatHandler = new FormatHandler();

    private TestWorkerExecutor workerExecutor;

    private ActionExecutors actionExecutors;

    private ApplicationStatusBar statusBar;

    private ProgressBar progressBar;

    private Panel progressPanel;

    private NoBorderButton workersButton;

    private AnnotationConfigApplicationContext context;

    private ApplicationContextInjector contextInjector;

    @Before
    public void setUp() throws Exception {
        workerExecutor = new TestWorkerExecutor();
        actionExecutors = new ActionExecutors(Set.of(workerExecutor));

        Translator translator = new TestTranslator();
        ApplicationUIHandler uiHandler = new ApplicationUIHandler(translator, emptySet());
        context = new AnnotationConfigApplicationContext();
        context.registerBean(Translator.class, () -> translator);
        context.registerBean(ApplicationUIHandler.class, () -> uiHandler);
        // used by the test workers
        context.registerBean(ActionExecutors.class, () -> actionExecutors);
        context.registerBean(ErrorHandler.class, () -> new ErrorHandler(translator, null));
        context.registerBean(WorkerProperties.class, WorkerProperties::new);
        // used by the copies dialog
        context.registerBean(WindowSettingsHandler.class, TestWindowSettingsHandler::new);
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);

        statusBar = new ApplicationStatusBar(
            translator,
            uiHandler,
            new TestIconInitializer(),
            formatHandler,
            actionExecutors);
        statusBar.initComponents();

        progressBar = getField("progressBar");
        progressPanel = getField("progressPanel");
        workersButton = getField("workersButton");
    }

    @After
    public void tearDown() throws Exception {
        CopyWorkersDialog workersDialog = getField("workersDialog");
        if (workersDialog != null) {
            workersDialog.dispose();
        }
        contextInjector.destroy();
        context.close();
    }

    @Test
    public void testProgressIsHiddenWhenNothingIsRunning() {
        assertFalse(progressPanel.isVisible());
    }

    @Test
    public void testProgressIsIndeterminateWhileNothingIsDone() {
        TestWorker copy = startCopy("copy");

        assertTrue(progressPanel.isVisible());
        assertTrue(progressBar.isIndeterminate());
        assertEquals("", progressBar.getString());
        assertNull(progressBar.getToolTipText());

        updateCopy(copy, 0, 100);

        assertTrue(progressBar.isIndeterminate());
    }

    @Test
    public void testProgressOfASingleCopy() {
        TestWorker copy = startCopy("copy");
        updateCopy(copy, 30, 120);

        assertProgress(25);
    }

    @Test
    public void testOverallProgressCombinesAllCopies() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");

        updateCopy(copy1, 50, 100);
        updateCopy(copy2, 0, 300);
        assertProgress(12);

        updateCopy(copy2, 150, 300);
        assertProgress(50);
    }

    @Test
    public void testOverallProgressIsWeightedByTheCopySizes() {
        TestWorker small = startCopy("small");
        TestWorker big = startCopy("big");

        updateCopy(small, 10, 10);
        updateCopy(big, 0, 990);

        assertProgress(1);
    }

    @Test
    public void testCopyNotYetSizedDoesNotCountInTheOverallProgress() {
        TestWorker copy1 = startCopy("copy1");
        startCopy("copy2");

        updateCopy(copy1, 40, 100);

        assertProgress(40);
    }

    @Test
    public void testOverallProgressDoesNotExceedHundredPercent() {
        TestWorker copy = startCopy("copy");
        updateCopy(copy, 150, 100);

        assertProgress(100);
    }

    @Test
    public void testFinishedCopyCountsAsDoneUntilAllCopiesAreFinished() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        updateCopy(copy1, 50, 100);
        updateCopy(copy2, 100, 300);
        assertProgress(37);

        finishCopy(copy1);

        assertTrue(progressPanel.isVisible());
        assertProgress(50);

        // the finished worker is removed from its executor, but still counted
        workerExecutor.remove(copy1.getId());
        updateCopy(copy2, 150, 300);

        assertProgress(62);

        finishCopy(copy2);

        assertFalse(progressPanel.isVisible());
        assertFalse(progressBar.isIndeterminate());
        assertEquals(0, progressBar.getValue());
        assertEquals("", progressBar.getString());
        assertNull(progressBar.getToolTipText());
    }

    @Test
    public void testNewCopyStartsAfterAllPreviousCopiesAreFinished() {
        TestWorker copy1 = startCopy("copy1");
        updateCopy(copy1, 100, 100);
        finishCopy(copy1);

        TestWorker copy2 = startCopy("copy2");
        updateCopy(copy2, 25, 100);

        assertProgress(25);
    }

    @Test
    public void testWorkersWithoutCopyProgressAreSkipped() {
        TestWorker other = startWorker("other", new ProgressModel());
        other.getProgressModel().updateProgress(90, 100);
        statusBar.progressUpdated(other.getProgressModel());

        assertFalse(progressPanel.isVisible());

        TestWorker copy = startCopy("copy");
        updateCopy(copy, 25, 100);

        assertProgress(25);

        statusBar.togglePauseAllProgresses();
        statusBar.stopAllProgresses();

        assertFalse(other.isPaused());
        assertFalse(other.isCancelled());
    }

    @Test
    public void testFinishedCopiesAreForgottenWhenStopped() {
        TestWorker copy1 = startCopy("copy1");
        startCopy("copy2");
        updateCopy(copy1, 100, 100);
        finishCopy(copy1);

        statusBar.stopAllProgresses();

        TestWorker copy3 = startCopy("copy3");
        updateCopy(copy3, 10, 100);

        assertProgress(10);
    }

    @Test
    public void testStopCancelsTheRunningCopiesAndHidesTheProgress() {
        TestWorker finishedCopy = startCopy("copy1");
        TestWorker runningCopy = startCopy("copy2");
        finishCopy(finishedCopy);

        statusBar.stopAllProgresses();

        assertFalse(finishedCopy.isCancelled());
        assertTrue(runningCopy.isCancelled());
        assertFalse(progressPanel.isVisible());
    }

    @Test
    public void testPauseAndResumeTheRunningCopies() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");

        statusBar.togglePauseAllProgresses();

        assertTrue(copy1.isPaused());
        assertTrue(copy2.isPaused());
        assertFalse(progressBar.isEnabled());

        statusBar.togglePauseAllProgresses();

        assertFalse(copy1.isPaused());
        assertFalse(copy2.isPaused());
        assertTrue(progressBar.isEnabled());
    }

    @Test
    public void testCopyStartedWhilePausedStartsPaused() {
        startCopy("copy1");
        statusBar.togglePauseAllProgresses();

        TestWorker copy2 = startCopy("copy2");

        assertTrue(copy2.isPaused());
    }

    @Test
    public void testPauseIsResetWhenAllCopiesAreFinished() {
        TestWorker copy1 = startCopy("copy1");
        statusBar.togglePauseAllProgresses();
        finishCopy(copy1);

        TestWorker copy2 = startCopy("copy2");

        assertFalse(copy2.isPaused());
        assertTrue(progressBar.isEnabled());
    }

    @Test
    public void testTooltipShowsTheSpeedAndTheRemainingTime() {
        TestWorker copy = startCopy("copy");
        updateCopy(copy, 100 * KILO, 400 * KILO, 10 * KILO);

        assertProgress(25, speedTooltip(25, 10 * KILO, 30));
    }

    @Test
    public void testTooltipShowsTheOverallSpeedOfTheRunningCopies() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        updateCopy(copy1, 100 * KILO, 500 * KILO, 10 * KILO);
        updateCopy(copy2, 100 * KILO, 500 * KILO, 30 * KILO);

        // remaining 800K at 40K/s
        assertProgress(20, speedTooltip(20, 40 * KILO, 20));
    }

    @Test
    public void testFinishedCopyDoesNotCountInTheOverallSpeed() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        updateCopy(copy1, 100 * KILO, 100 * KILO, 50 * KILO);
        updateCopy(copy2, 100 * KILO, 300 * KILO, 20 * KILO);

        finishCopy(copy1);

        // remaining 200K at 20K/s, done 200K of 400K
        assertProgress(50, speedTooltip(50, 20 * KILO, 10));
    }

    @Test
    public void testTooltipShowsOnlyThePercentWhileTheSpeedIsUnknown() {
        TestWorker copy = startCopy("copy");
        updateCopy(copy, 50, 100);

        assertProgress(50);
    }

    @Test
    public void testTooltipShowsOnlyThePercentWhilePaused() {
        TestWorker copy = startCopy("copy");
        statusBar.togglePauseAllProgresses();

        updateCopy(copy, 100 * KILO, 400 * KILO, 10 * KILO);

        assertProgress(25);
    }

    @Test
    public void testEjectButtonIsOnTheLeftOfTheProgressBar() {
        BorderLayout layout = (BorderLayout) progressPanel.getLayout();

        assertSame(workersButton, layout.getLayoutComponent(WEST));
        assertSame(progressBar, layout.getLayoutComponent(CENTER));
        assertEquals(SHOW_WORKERS_KEY, workersButton.getToolTipText());
    }

    @Test
    public void testEjectButtonShowsTheRunningCopies() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");

        workersButton.doClick();

        assertTrue(statusBar.isWorkersDialogShown());
        assertEquals(List.of(copy1, copy2), workersDialog().getListedWorkers());
    }

    @Test
    public void testEjectButtonHidesTheShownCopies() {
        assumeDisplay();
        startCopy("copy");

        workersButton.doClick();
        workersButton.doClick();

        assertFalse(statusBar.isWorkersDialogShown());
    }

    @Test
    public void testShownCopiesDoNotIncludeOtherWorkers() throws Exception {
        assumeDisplay();
        startWorker("other", new ProgressModel());

        workersButton.doClick();

        assertEquals(emptyList(), workersDialog().getListedWorkers());
    }

    @Test
    public void testStartedCopyIsAddedToTheShownCopies() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        workersButton.doClick();

        TestWorker copy2 = startCopy("copy2");

        assertEquals(List.of(copy1, copy2), workersDialog().getListedWorkers());
    }

    @Test
    public void testShownCopiesAreUpdatedOnProgress() throws Exception {
        assumeDisplay();
        TestWorker copy = startCopy("copy");
        workersButton.doClick();

        ((CopyProgressModel<Streamer<?>, Streamer<?>>) copy.getProgressModel()).setTotalItems(4);
        updateCopy(copy, 0, 100);

        assertEquals("action_preparing[4]", workersDialog().getWorkerRow(copy).getFileLabel().getText());
    }

    @Test
    public void testFinishedCopyIsRemovedFromTheShownCopies() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        workersButton.doClick();

        finishCopy(copy1);

        assertTrue(statusBar.isWorkersDialogShown());
        assertEquals(List.of(copy2), workersDialog().getListedWorkers());
    }

    @Test
    public void testShownCopiesAreHiddenWhenAllCopiesFinish() {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        workersButton.doClick();

        finishCopy(copy1);
        finishCopy(copy2);

        assertFalse(statusBar.isWorkersDialogShown());
    }

    @Test
    public void testShownCopiesAreHiddenWhenAllCopiesAreStopped() {
        assumeDisplay();
        startCopy("copy");
        workersButton.doClick();

        statusBar.stopAllProgresses();

        assertFalse(statusBar.isWorkersDialogShown());
    }

    @Test
    public void testProgressIsPausedOnlyWhenAllCopiesArePausedFromTheShownCopies() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        workersButton.doClick();

        workersDialog().getWorkerRow(copy1).getPauseButton().doClick();

        assertTrue(copy1.isPaused());
        assertFalse(copy2.isPaused());
        assertTrue(progressBar.isEnabled());

        workersDialog().getWorkerRow(copy2).getPauseButton().doClick();

        assertTrue(copy2.isPaused());
        assertFalse(progressBar.isEnabled());

        workersDialog().getWorkerRow(copy1).getPauseButton().doClick();

        assertFalse(copy1.isPaused());
        assertTrue(progressBar.isEnabled());
    }

    @Test
    public void testPauseAllIsShownInTheShownCopies() throws Exception {
        assumeDisplay();
        TestWorker copy = startCopy("copy");
        workersButton.doClick();

        statusBar.togglePauseAllProgresses();

        assertEquals("form_copy_resume", workersDialog().getWorkerRow(copy).getPauseButton().getToolTipText());
    }

    @Test
    public void testCopyStartedWhilePausedDoesNotPauseTheResumedCopies() {
        TestWorker copy1 = startCopy("copy1");
        statusBar.togglePauseAllProgresses();
        copy1.setPaused(false);

        TestWorker copy2 = startCopy("copy2");

        assertTrue(copy2.isPaused());
        assertFalse(copy1.isPaused());
    }

    @Test
    public void testCopyStartedAfterPausingTheOnlyCopyFromTheShownCopiesRuns() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        workersButton.doClick();
        workersDialog().getWorkerRow(copy1).getPauseButton().doClick();
        assertFalse(progressBar.isEnabled());

        TestWorker copy2 = startCopy("copy2");
        workersButton.doClick();
        workersButton.doClick();

        assertTrue(copy1.isPaused());
        assertFalse(copy2.isPaused());
        assertTrue(progressBar.isEnabled());
        assertEquals("form_copy_resume", workersDialog().getWorkerRow(copy1).getPauseButton().getToolTipText());
        assertEquals("form_copy_pause", workersDialog().getWorkerRow(copy2).getPauseButton().getToolTipText());
    }

    @Test
    public void testCopyStartedAfterResumingACopyPausedFromTheStatusBarRuns() throws Exception {
        assumeDisplay();
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        statusBar.togglePauseAllProgresses();
        workersButton.doClick();
        workersDialog().getWorkerRow(copy1).getPauseButton().doClick();

        TestWorker copy3 = startCopy("copy3");

        assertFalse(copy1.isPaused());
        assertTrue(copy2.isPaused());
        assertFalse(copy3.isPaused());
    }

    @Test
    public void testCopyStartedAfterResumingAllFromTheStatusBarRuns() {
        startCopy("copy1");
        statusBar.togglePauseAllProgresses();
        statusBar.togglePauseAllProgresses();

        TestWorker copy2 = startCopy("copy2");

        assertFalse(copy2.isPaused());
        assertTrue(progressBar.isEnabled());
    }

    @Test
    public void testProgressIsPausedWhenTheOnlyRunningCopyFinishes() {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        copy1.setPaused(true);

        finishCopy(copy2);

        assertFalse(progressBar.isEnabled());
    }

    @Test
    public void testReinitializedStatusBarHasOnlyTheNewProgress() throws Exception {
        startCopy("copy");

        reinitialize();

        assertEquals(1, statusBar.getComponentCount());
        assertSame(progressPanel, statusBar.getComponent(0));
        assertSame(progressPanel, ((BorderLayout) statusBar.getLayout()).getLayoutComponent(CENTER));
    }

    @Test
    public void testProgressIsShownAgainAfterReinitializingWhileACopyIsRunning() throws Exception {
        TestWorker copy = startCopy("copy");
        updateCopy(copy, 30, 120);

        reinitialize();

        assertTrue(progressPanel.isVisible());
        assertProgress(25);
        assertTrue(statusBar.getPreferredSize().height > 0);
    }

    @Test
    public void testProgressIsHiddenAfterReinitializingWithoutRunningCopies() throws Exception {
        reinitialize();

        assertFalse(progressPanel.isVisible());
    }

    @Test
    public void testFinishedCopiesAreStillCountedAfterReinitializing() throws Exception {
        TestWorker copy1 = startCopy("copy1");
        TestWorker copy2 = startCopy("copy2");
        updateCopy(copy1, 100, 100);
        updateCopy(copy2, 0, 100);
        finishCopy(copy1);

        reinitialize();
        updateCopy(copy2, 50, 100);

        assertProgress(75);
    }

    @Test
    public void testPausedProgressIsKeptAfterReinitializing() throws Exception {
        startCopy("copy");
        statusBar.togglePauseAllProgresses();

        reinitialize();

        assertFalse(progressBar.isEnabled());
        assertEquals(RESUME_PROGRESS_KEY, pauseButton().getToolTipText());

        TestWorker started = startCopy("started");
        assertTrue(started.isPaused());
    }

    @Test
    public void testProgressIsUpdatedAfterReinitializing() throws Exception {
        TestWorker copy = startCopy("copy");

        reinitialize();
        updateCopy(copy, 60, 120);

        assertProgress(50);
    }

    @Test
    public void testProgressIsHiddenWhenTheCopyFinishesAfterReinitializing() throws Exception {
        TestWorker copy = startCopy("copy");

        reinitialize();
        finishCopy(copy);

        assertFalse(progressPanel.isVisible());
    }

    @Test
    public void testWorkersDialogIsClosedWhenReinitializing() throws Exception {
        assumeDisplay();
        startCopy("copy");
        workersButton.doClick();
        assertTrue(statusBar.isWorkersDialogShown());

        reinitialize();

        assertFalse(statusBar.isWorkersDialogShown());
        workersButton.doClick();
        assertTrue(statusBar.isWorkersDialogShown());
    }

    /**
     * Initialize the status bar components again, as on application frame reload (e.g. look-and-feel change).
     */
    private void reinitialize() throws ReflectiveOperationException {
        statusBar.initComponents();
        progressBar = getField("progressBar");
        progressPanel = getField("progressPanel");
        workersButton = getField("workersButton");
    }

    private NoBorderButton pauseButton() throws ReflectiveOperationException {
        return getField("pauseButton");
    }

    private void assumeDisplay() {
        assumeFalse("The copies dialog needs a display", GraphicsEnvironment.isHeadless());
    }

    private CopyWorkersDialog workersDialog() throws ReflectiveOperationException {
        return getField("workersDialog");
    }

    private TestWorker startCopy(String id) {
        return startWorker(id, new TestCopyProgressModel());
    }

    private TestWorker startWorker(String id, ProgressModel progressModel) {
        workerExecutor.execute(new TestActionModel(id, progressModel));
        TestWorker worker = workerExecutor.lastWorker;
        statusBar.progressStarted(progressModel);
        return worker;
    }

    private void updateCopy(TestWorker copy, long progressDone, long progressTotalSize) {
        updateCopy(copy, progressDone, progressTotalSize, 0);
    }

    private void updateCopy(TestWorker copy, long progressDone, long progressTotalSize, long speed) {
        TestCopyProgressModel progressModel = (TestCopyProgressModel) copy.getProgressModel();
        progressModel.updateProgress(progressDone, progressTotalSize);
        progressModel.speed = speed;
        statusBar.progressUpdated(progressModel);
    }

    /**
     * Finish a copy as its worker does: the worker is done
     * and still in its executor when the progress finished event is sent.
     */
    private void finishCopy(TestWorker copy) {
        copy.run();
        assertTrue(copy.isDone());
        statusBar.progressFinished(copy.getProgressModel());
    }

    private String speedTooltip(int percent, long speed, long remainingSeconds) {
        return percent + "% - " + TestTranslator.format(PROGRESS_SPEED_KEY,
            formatHandler.formatMemorySize(speed),
            formatHandler.formatTime(remainingSeconds));
    }

    private void assertProgress(int expectedPercent) {
        assertProgress(expectedPercent, expectedPercent + "%");
    }

    private void assertProgress(int expectedPercent, String expectedTooltip) {
        assertTrue(progressPanel.isVisible());
        assertFalse(progressBar.isIndeterminate());
        assertEquals(expectedPercent, progressBar.getValue());
        assertEquals(expectedPercent + "%", progressBar.getString());
        assertEquals(expectedTooltip, progressBar.getToolTipText());
    }

    @SuppressWarnings("unchecked")
    private <T> T getField(String name) throws ReflectiveOperationException {
        Field field = ApplicationStatusBar.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(statusBar);
    }

    private record TestActionModel(String executionId, ProgressModel progressModel) implements ActionModel {

        @Override
        public String getExecutionId() {
            return executionId;
        }

        @Override
        public String getActionId() {
            return TestWorkerExecutor.TEST_ACTION_ID;
        }
    }

    /**
     * Copy progress model with a given speed, instead of the speed computed from the elapsed time.
     */
    private static class TestCopyProgressModel extends CopyProgressModel<Streamer<?>, Streamer<?>> {

        private long speed;

        @Override
        public long getSpeed() {
            return speed;
        }
    }

    private class TestWorker extends Worker<WorkerModel<Object>, Object, ProgressModel> {

        private TestWorker(TestActionModel actionModel) {
            super(actionModel, null, actionModel.progressModel());
            this.actionExecutors = ApplicationStatusBarTest.this.actionExecutors;
        }

        /**
         * The test worker is not started in background: it is finished by running it synchronously.
         */
        @Override
        public void start() {
        }

        @Override
        protected void doWork() {
        }
    }

    private class TestWorkerExecutor extends WorkerExecutor<TestActionModel, TestWorker> {

        private static final String TEST_ACTION_ID = "test-copy";

        private TestWorker lastWorker;

        @Override
        protected TestWorker createWorker(TestActionModel actionModel) {
            lastWorker = new TestWorker(actionModel);
            return lastWorker;
        }

        @Override
        public String getHandledAction() {
            return TEST_ACTION_ID;
        }
    }

    private static class TestTranslator implements Translator {

        @Override
        public void init(Locale locale) {
        }

        @Override
        public String translate(String key, Object... parameters) {
            return format(key, parameters);
        }

        private static String format(String key, Object... parameters) {
            return parameters.length == 0 ?
                key :
                key + Stream.of(parameters)
                    .map(String::valueOf)
                    .collect(joining(", ", "[", "]"));
        }

        @Override
        public Optional<Locale> getLocale() {
            return Optional.empty();
        }

        @Override
        public Map<String, Locale> getAvailableLocales() {
            return emptyMap();
        }
    }

    private static class TestIconInitializer extends IconInitializer {

        private TestIconInitializer() {
            super(null, null);
        }

        @Override
        public void updateIcon(IconHolder... iconHolders) {
        }
    }

    /**
     * Window settings handler for the dialogs which do not manage their window settings:
     * nothing is loaded or saved.
     */
    private static class TestWindowSettingsHandler implements WindowSettingsHandler {

        @Override
        public WindowSettings loadWindowSettings(WindowSettings defaultSettings) {
            return defaultSettings;
        }

        @Override
        public void saveWindowSettings(WindowSettings settings) {
        }
    }
}
