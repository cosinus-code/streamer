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
package org.cosinus.streamer.ui.dialog;

import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.ui.action.execute.copy.CopyProgressModel;
import org.cosinus.streamer.ui.dialog.CopyWorkersDialog.WorkerRow;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.context.ApplicationContextInjector;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.error.ErrorHandler;
import org.cosinus.swing.worker.WorkerProperties;
import org.cosinus.swing.icon.IconHolder;
import org.cosinus.swing.image.icon.IconInitializer;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.cosinus.swing.form.control.NoBorderButton;
import org.cosinus.swing.worker.Worker;
import org.cosinus.swing.worker.WorkerModel;
import org.cosinus.swing.window.WindowSettings;
import org.cosinus.swing.window.WindowSettingsHandler;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static java.awt.BorderLayout.CENTER;
import static java.awt.BorderLayout.EAST;
import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.UUID.randomUUID;
import static java.util.stream.Collectors.joining;
import static javax.swing.SwingUtilities.invokeAndWait;
import static org.cosinus.streamer.ui.dialog.CopyWorkersDialog.MAX_DIALOG_HEIGHT;
import static org.cosinus.streamer.ui.dialog.CopyWorkersDialog.MAX_DIALOG_WIDTH;
import static org.cosinus.streamer.ui.dialog.CopyWorkersDialog.MIN_DIALOG_WIDTH;
import static org.cosinus.streamer.ui.dialog.CopyWorkersDialog.PAUSE_WORKER_KEY;
import static org.cosinus.streamer.ui.dialog.CopyWorkersDialog.RESUME_WORKER_KEY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

/**
 * The copy workers dialog lists the running copy workers,
 * each one with the name of the file currently copied to (left),
 * the percentage done of the copy, with the copy speed and the remaining time in its tooltip,
 * and its pause/resume and stop buttons (right).
 * <p>
 * The list is synchronized with the running workers on every refresh:
 * the file names are updated, the started workers are added and the finished ones are removed.
 * <p>
 * The workers are not started: the test controls the list of running workers and their progress.
 * The dialog is not shown.
 * <p>
 * The row buttons are styled with the {@link ApplicationUIHandler} injected through the static application context,
 * so a minimal context is created, with the beans used by the dialog and by the test workers.
 */
public class CopyWorkersDialogTest {

    private final List<Worker<?, ?, ?>> runningWorkers = new CopyOnWriteArrayList<>();

    private CopyWorkersDialog dialog;

    private final FormatHandler formatHandler = new FormatHandler();

    private int pauseNotifications;

    private AnnotationConfigApplicationContext context;

    private ApplicationContextInjector contextInjector;

    @Before
    public void setUp() throws Exception {
        assumeFalse("A dialog needs a display", GraphicsEnvironment.isHeadless());

        Translator translator = new TestTranslator();
        context = new AnnotationConfigApplicationContext();
        context.registerBean(Translator.class, () -> translator);
        context.registerBean(ApplicationUIHandler.class, () -> new ApplicationUIHandler(translator, emptySet()));
        // used by the test workers
        context.registerBean(ActionExecutors.class, () -> new ActionExecutors(emptySet()));
        context.registerBean(ErrorHandler.class, () -> new ErrorHandler(translator, null));
        context.registerBean(WorkerProperties.class, WorkerProperties::new);
        // used by the copies dialog
        context.registerBean(WindowSettingsHandler.class, TestWindowSettingsHandler::new);
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);
    }

    @After
    public void tearDown() throws Exception {
        if (dialog != null) {
            invokeAndWait(dialog::dispose);
        }
        if (contextInjector != null) {
            contextInjector.destroy();
            context.close();
        }
    }

    @Test
    public void testDialogListsTheRunningWorkers() throws Exception {
        TestWorker copy1 = startCopy();
        TestWorker copy2 = startCopy();

        openDialog();

        assertEquals(List.of(copy1, copy2), dialog.getListedWorkers());
    }

    @Test
    public void testWorkerShowsPreparingBeforeCopyingAFile() throws Exception {
        TestWorker copy = startCopy();
        copy.getProgressModel().setTotalItems(3);

        openDialog();

        assertEquals("action_preparing[3]", row(copy).fileLabel.getText());
        assertNull(row(copy).fileLabel.getToolTipText());
    }

    @Test
    public void testWorkerShowsTheFileCopiedTo() throws Exception {
        TestWorker copy = startCopy();
        copyFile(copy, "/tmp/target/a.txt");

        openDialog();

        assertEquals("a.txt", row(copy).fileLabel.getText());
        assertEquals("/tmp/target/a.txt", row(copy).fileLabel.getToolTipText());
    }

    @Test
    public void testFileNameIsUpdatedOnRefresh() throws Exception {
        TestWorker copy = startCopy();
        copyFile(copy, "/tmp/target/a.txt");
        openDialog();

        copyFile(copy, "/tmp/target/b.txt");
        refresh();

        assertEquals("b.txt", row(copy).fileLabel.getText());
    }

    @Test
    public void testStartedWorkerIsAddedOnRefresh() throws Exception {
        TestWorker copy1 = startCopy();
        openDialog();

        TestWorker copy2 = startCopy();
        refresh();

        assertEquals(List.of(copy1, copy2), dialog.getListedWorkers());
    }

    @Test
    public void testFinishedWorkerIsRemovedOnRefresh() throws Exception {
        TestWorker copy1 = startCopy();
        TestWorker copy2 = startCopy();
        openDialog();

        runningWorkers.remove(copy1);
        refresh();

        assertEquals(List.of(copy2), dialog.getListedWorkers());
        assertNull(dialog.getWorkerRow(copy1));
    }

    @Test
    public void testFileNameIsLeftAndPercentAndButtonsAreRight() throws Exception {
        TestWorker copy = startCopy();
        openDialog();

        WorkerRow row = row(copy);
        BorderLayout rowLayout = (BorderLayout) row.getLayout();
        assertSame(row.fileLabel, rowLayout.getLayoutComponent(CENTER));
        assertEquals(SwingConstants.LEADING, row.fileLabel.getHorizontalAlignment());

        JPanel eastPanel = (JPanel) rowLayout.getLayoutComponent(EAST);
        assertEquals(FlowLayout.RIGHT, ((FlowLayout) eastPanel.getLayout()).getAlignment());
        List<Component> eastComponents = List.of(eastPanel.getComponents());
        assertTrue(eastComponents.indexOf(row.percentLabel) < eastComponents.indexOf(row.pauseButton));
        assertTrue(eastComponents.indexOf(row.pauseButton) < eastComponents.indexOf(row.stopButton));
        assertSame(row.stopButton, eastPanel.getComponent(eastPanel.getComponentCount() - 1));
    }

    @Test
    public void testPercentIsEmptyWhilePreparing() throws Exception {
        TestWorker copy = startCopy();
        copy.getProgressModel().updateProgress(0, 100);

        openDialog();

        assertEquals("", row(copy).percentLabel.getText());
    }

    @Test
    public void testPercentShowsTheProgressOfTheCopy() throws Exception {
        TestWorker copy = startCopy();
        copy.getProgressModel().updateProgress(40, 100);

        openDialog();

        assertEquals("40%", row(copy).percentLabel.getText());
    }

    @Test
    public void testPercentIsUpdatedOnRefresh() throws Exception {
        TestWorker copy = startCopy();
        copy.getProgressModel().updateProgress(40, 100);
        openDialog();

        copy.getProgressModel().updateProgress(75, 100);
        refresh();

        assertEquals("75%", row(copy).percentLabel.getText());
    }

    @Test
    public void testPercentColumnIsAlignedInAllTheRows() throws Exception {
        TestWorker copy1 = startCopy();
        copyFile(copy1, "/tmp/target/short.txt");
        copy1.getProgressModel().updateProgress(5, 100);
        TestWorker copy2 = startCopy();
        copyFile(copy2, "/tmp/target/a-much-longer-file-name.txt");
        copy2.getProgressModel().updateProgress(100, 100);
        openDialog();

        dock();

        JLabel percent1 = row(copy1).percentLabel;
        JLabel percent2 = row(copy2).percentLabel;
        assertEquals("5%", percent1.getText());
        assertEquals("100%", percent2.getText());
        assertEquals(SwingConstants.RIGHT, percent1.getHorizontalAlignment());
        assertEquals(percent2.getWidth(), percent1.getWidth());
        assertEquals(percent2.getX(), percent1.getX());
        assertTrue(percent1.getWidth() >= percent1.getFontMetrics(percent1.getFont()).stringWidth("100%"));
    }

    @Test
    public void testPauseAndResumeOnlyTheWorker() throws Exception {
        TestWorker copy1 = startCopy();
        TestWorker copy2 = startCopy();
        openDialog();
        assertEquals(PAUSE_WORKER_KEY, row(copy1).pauseButton.getToolTipText());

        invokeAndWait(row(copy1).pauseButton::doClick);

        assertTrue(copy1.isPaused());
        assertFalse(copy2.isPaused());
        assertEquals(RESUME_WORKER_KEY, row(copy1).pauseButton.getToolTipText());
        assertEquals(1, pauseNotifications);

        invokeAndWait(row(copy1).pauseButton::doClick);

        assertFalse(copy1.isPaused());
        assertEquals(PAUSE_WORKER_KEY, row(copy1).pauseButton.getToolTipText());
        assertEquals(2, pauseNotifications);
    }

    @Test
    public void testPauseButtonFollowsAWorkerPausedOutsideTheDialog() throws Exception {
        TestWorker copy = startCopy();
        openDialog();

        copy.setPaused(true);
        refresh();

        assertEquals(RESUME_WORKER_KEY, row(copy).pauseButton.getToolTipText());
    }

    @Test
    public void testStopOnlyTheWorker() throws Exception {
        TestWorker copy1 = startCopy();
        TestWorker copy2 = startCopy();
        openDialog();

        invokeAndWait(row(copy2).stopButton::doClick);

        assertFalse(copy1.cancelled);
        assertTrue(copy2.cancelled);
    }

    @Test
    public void testButtonsHaveNoBorders() throws Exception {
        TestWorker copy = startCopy();
        openDialog();

        assertNoBorder(row(copy).pauseButton);
        assertNoBorder(row(copy).stopButton);
    }

    @Test
    public void testAddedWorkerButtonsHaveNoBorders() throws Exception {
        openDialog();
        TestWorker copy = startCopy();
        refresh();

        assertNoBorder(row(copy).pauseButton);
        assertNoBorder(row(copy).stopButton);
    }

    @Test
    public void testDialogShowsAllTheRowsWithoutScrollBars() throws Exception {
        for (int index = 0; index < 3; index++) {
            copyFile(startCopy(), "/tmp/target/file" + index + ".txt");
        }
        openDialog();

        dock();

        JScrollPane scrollPane = scrollPane();
        assertFalse(scrollPane.getVerticalScrollBar().isVisible());
        assertFalse(scrollPane.getHorizontalScrollBar().isVisible());
        assertEquals(scrollPane.getViewport().getView().getPreferredSize().height,
            scrollPane.getViewport().getExtentSize().height);
        assertTrue(dialog.getWidth() >= MIN_DIALOG_WIDTH);
    }

    @Test
    public void testLongFileNameIsTruncatedWithoutHorizontalScrollBar() throws Exception {
        TestWorker copy = startCopy();
        copyFile(copy, "/tmp/target/" + "a-very-long-file-name-".repeat(30) + ".txt");
        openDialog();

        dock();

        JScrollPane scrollPane = scrollPane();
        assertEquals(MAX_DIALOG_WIDTH, dialog.getWidth());
        assertFalse(scrollPane.getHorizontalScrollBar().isVisible());
        assertTrue(row(copy).fileLabel.getWidth() < row(copy).fileLabel.getPreferredSize().width);
        // the buttons stay inside the row, on its right side
        Component buttonsPanel = row(copy).stopButton.getParent();
        assertEquals(row(copy).getWidth(), buttonsPanel.getX() + buttonsPanel.getWidth());
    }

    @Test
    public void testManyRowsAreScrolledVertically() throws Exception {
        for (int index = 0; index < 50; index++) {
            startCopy();
        }
        openDialog();

        dock();

        JScrollPane scrollPane = scrollPane();
        assertEquals(MAX_DIALOG_HEIGHT, dialog.getHeight());
        assertTrue(scrollPane.getVerticalScrollBar().isVisible());
        assertFalse(scrollPane.getHorizontalScrollBar().isVisible());
    }

    private void assertNoBorder(NoBorderButton button) {
        assertTrue(button.getUI() instanceof BasicButtonUI);
        assertTrue(button.getBorder() instanceof EmptyBorder);
    }

    private void dock() throws Exception {
        invokeAndWait(dialog::dock);
    }

    private JScrollPane scrollPane() {
        return (JScrollPane) dialog.getContentPane().getComponent(0);
    }

    @Test
    public void testPercentTooltipShowsTheSpeedAndTheRemainingTime() throws Exception {
        TestWorker copy = startCopy();
        updateCopy(copy, 40, 100, 2048, 30);

        openDialog();

        assertEquals(speedTooltip(2048, 30), row(copy).percentLabel.getToolTipText());
    }

    @Test
    public void testPercentTooltipIsUpdatedOnRefresh() throws Exception {
        TestWorker copy = startCopy();
        updateCopy(copy, 40, 100, 2048, 30);
        openDialog();

        updateCopy(copy, 70, 100, 4096, 7);
        refresh();

        assertEquals(speedTooltip(4096, 7), row(copy).percentLabel.getToolTipText());
    }

    @Test
    public void testNoPercentTooltipWhilePreparing() throws Exception {
        TestWorker copy = startCopy();
        updateCopy(copy, 0, 100, 2048, 30);

        openDialog();

        assertNull(row(copy).percentLabel.getToolTipText());
    }

    @Test
    public void testNoPercentTooltipWhileTheSpeedIsUnknown() throws Exception {
        TestWorker copy = startCopy();
        updateCopy(copy, 40, 100, 0, 0);

        openDialog();

        assertNull(row(copy).percentLabel.getToolTipText());
    }

    @Test
    public void testNoPercentTooltipWhilePaused() throws Exception {
        TestWorker copy = startCopy();
        updateCopy(copy, 40, 100, 2048, 30);
        openDialog();

        invokeAndWait(row(copy).pauseButton::doClick);

        assertNull(row(copy).percentLabel.getToolTipText());

        invokeAndWait(row(copy).pauseButton::doClick);

        assertEquals(speedTooltip(2048, 30), row(copy).percentLabel.getToolTipText());
    }

    private void updateCopy(TestWorker copy, long progressDone, long progressTotalSize,
                            long speed, long remainingTime) {
        TestCopyProgressModel progressModel = (TestCopyProgressModel) copy.getProgressModel();
        progressModel.updateProgress(progressDone, progressTotalSize);
        progressModel.speed = speed;
        progressModel.remainingTime = remainingTime;
    }

    private String speedTooltip(long speed, long remainingTime) {
        return new TestTranslator().translate(CopyWorkersDialog.WORKER_SPEED_KEY,
            formatHandler.formatMemorySize(speed),
            formatHandler.formatTime(remainingTime));
    }

    private TestWorker startCopy() {
        TestWorker worker = new TestWorker();
        runningWorkers.add(worker);
        return worker;
    }

    private void copyFile(TestWorker worker, String target) {
        worker.getProgressModel().startStreamerProgress(new TestStreamer(Path.of("/tmp/source")),
            new TestStreamer(Path.of(target)));
    }

    private void openDialog() throws Exception {
        invokeAndWait(() -> dialog = new CopyWorkersDialog(
            null,
            null,
            new TestTranslator(),
            new TestIconInitializer(),
            formatHandler,
            () -> List.copyOf(runningWorkers),
            () -> pauseNotifications++));
    }

    private void refresh() throws Exception {
        invokeAndWait(dialog::refreshWorkers);
    }

    private WorkerRow row(TestWorker worker) {
        return dialog.getWorkerRow(worker);
    }

    private static class TestWorker
        extends Worker<WorkerModel<Object>, Object, CopyProgressModel<Streamer<?>, Streamer<?>>> {

        private boolean cancelled;

        private TestWorker() {
            super(new TestActionModel(), null, new TestCopyProgressModel());
        }

        @Override
        protected void doWork() {
        }

        /**
         * The test worker is not started, so the cancel is only recorded.
         */
        @Override
        public boolean cancel() {
            cancelled = true;
            return true;
        }
    }

    /**
     * Copy progress model with a given speed and remaining time, instead of computed from the elapsed time.
     */
    private static class TestCopyProgressModel extends CopyProgressModel<Streamer<?>, Streamer<?>> {

        private long speed;

        private long remainingTime;

        @Override
        public long getSpeed() {
            return speed;
        }

        @Override
        public long getRemainingTime() {
            return remainingTime;
        }
    }

    private static class TestActionModel implements ActionModel {

        private final String executionId = randomUUID().toString();

        @Override
        public String getExecutionId() {
            return executionId;
        }

        @Override
        public String getActionId() {
            return "test-copy";
        }
    }

    private record TestStreamer(Path path) implements Streamer<byte[]> {

        @Override
        public Stream<byte[]> stream() {
            return Stream.empty();
        }

        @Override
        public ParentStreamer<?> getParent() {
            return null;
        }

        @Override
        public Path getPath() {
            return path;
        }
    }

    private static class TestTranslator implements Translator {

        @Override
        public void init(Locale locale) {
        }

        @Override
        public String translate(String key, Object... parameters) {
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
