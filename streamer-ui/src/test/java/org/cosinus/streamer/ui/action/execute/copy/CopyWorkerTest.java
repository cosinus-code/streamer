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
package org.cosinus.streamer.ui.action.execute.copy;

import org.cosinus.streamer.api.BinaryStreamer;
import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.api.expand.BinaryExpanderHandler;
import org.cosinus.streamer.api.transform.TransformBinaryStreamerHandler;
import org.cosinus.streamer.ui.view.ApplicationStatusBar;
import org.cosinus.streamer.ui.action.execute.move.MoveActionModel;
import org.cosinus.streamer.ui.action.execute.move.MoveWorker;
import org.cosinus.streamer.ui.action.execute.move.MoveWorkerModel;
import org.cosinus.streamer.ui.view.PanelLocation;
import org.cosinus.streamer.ui.view.StreamerView;
import org.cosinus.streamer.ui.view.table.grid.GridView;
import org.cosinus.streamer.ui.view.table.details.DetailsView;
import org.cosinus.swing.preference.Preferences;
import org.cosinus.swing.progress.ProgressListener;
import org.cosinus.swing.progress.ProgressModel;
import org.cosinus.swing.worker.WorkerExecutor;
import org.cosinus.swing.worker.WorkerModel;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.error.AbortActionException;
import org.cosinus.swing.error.ActionException;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static java.util.Collections.emptyList;
import static org.cosinus.streamer.ui.action.execute.copy.CopyWorker.COPY_ASYNC_DELAY;
import static org.cosinus.streamer.ui.view.PanelLocation.LEFT;
import static org.cosinus.streamer.ui.view.PanelLocation.RIGHT;
import static org.cosinus.streamer.ui.preference.StreamerPreferences.WAIT_FOR_COPY;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * When the user waits for a copy to finish (the "wait-for-copy" preference),
 * the copy runs without delay and its progress is shown only in the progress dialog.
 * <p>
 * After the copy is sent to background ("Run in background" from the progress dialog),
 * it uses the background delay, to keep the application responsive,
 * and its progress is shown in the application status bar.
 * <p>
 * The worker is not started: no application context is set,
 * so the preferences and the status bar are injected by the test.
 */
public class CopyWorkerTest {

    private TestPreferences preferences;

    private RecordingStatusBar statusBar;

    private TestCopyWorker worker;

    @Before
    public void setUp() throws Exception {
        preferences = new TestPreferences();
        statusBar = new RecordingStatusBar();
        worker = new TestCopyWorker();
        setField(worker, "preferences", preferences);
        setField(worker, "applicationStatusBar", statusBar);
    }

    @Test
    public void testNoDelayWhileWaitingForCopy() {
        preferences.waitForCopy = true;

        assertEquals(Integer.valueOf(0), worker.getDelay());
    }

    @Test
    public void testBackgroundDelayWhenNotWaitingForCopy() {
        preferences.waitForCopy = false;

        assertEquals(Integer.valueOf(COPY_ASYNC_DELAY), worker.getDelay());
    }

    @Test
    public void testBackgroundDelayAfterRunInBackground() {
        preferences.waitForCopy = true;

        worker.runInBackground();

        assertEquals(Integer.valueOf(COPY_ASYNC_DELAY), worker.getDelay());
    }

    @Test
    public void testRunInBackgroundShowsTheProgressInTheStatusBar() {
        worker.runInBackground();

        assertEquals(List.of("started"), statusBar.events);
        assertSame(worker.getProgressModel(), statusBar.progressModels.getFirst());
    }

    @Test
    public void testStatusBarIsNotNotifiedBeforeRunInBackground() {
        worker.fireProgressUpdated();
        worker.fireProgressFinished();

        assertEquals(emptyList(), statusBar.events);
    }

    @Test
    public void testStatusBarIsNotifiedOfTheProgressAfterRunInBackground() {
        worker.runInBackground();

        worker.fireProgressUpdated();
        worker.fireProgressFinished();

        assertEquals(List.of("started", "updated", "finished"), statusBar.events);
        statusBar.progressModels
            .forEach(progressModel -> assertSame(worker.getProgressModel(), progressModel));
    }

    @Test
    public void testTargetFullSizeIsTheSizeOfTheSourceFile() {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        TestStreamer file = new TestStreamer(Path.of("/source/dir/file.txt"), 1234, false);

        Streamer<?> target = new TargetCopyWorker(source, destination).targetStreamer(file);

        assertEquals(Path.of("/destination/dir/file.txt"), target.getPath());
        assertEquals(1234, target.getFullSize());
        assertEquals(0, target.getSize());
    }

    @Test
    public void testTargetFullSizeIsNotSetForAFolder() {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        TestStreamer folder = new TestStreamer(Path.of("/source/dir"), 4096, true);

        TestStreamer target = new TargetCopyWorker(source, destination).targetStreamer(folder);

        assertEquals(-1, target.fullSize);
    }

    @Test
    public void testNoTargetCreatedIsAccepted() {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        destination.creates = false;

        assertNull(new TargetCopyWorker(source, destination)
            .targetStreamer(new TestStreamer(Path.of("/source/file"), 10, false)));
    }

    @Test
    public void testTargetFullSizeIsResetWhenItsCopyFinishesSuccessfully() throws Exception {
        TargetCopyWorker copyWorker = copyingWorker();
        TestStreamer file = new TestStreamer(Path.of("/source/file.txt"), 3, false);
        file.binary = new TestBinaryStreamer(Path.of("/source/file.txt"), new byte[]{1, 2, 3});
        TestStreamer target = copyWorker.targetStreamer(file);
        target.binary = new TestBinaryStreamer(target.getPath(), null);
        // the full size file of the target is shared by its binary streamer
        target.binary.fullSize = target.getFullSize();

        copyWorker.copyStreamer(new CopyUnit<>(file, target));

        assertArrayEquals(new byte[]{1, 2, 3}, target.binary.written.toByteArray());
        assertEquals(1, target.binary.fullSizeResets);
        assertEquals(3, target.binary.getFullSize());
    }

    @Test
    public void testTargetFullSizeIsKeptWhenItsCopyFails() throws Exception {
        TargetCopyWorker copyWorker = copyingWorker();
        TestStreamer file = new TestStreamer(Path.of("/source/file.txt"), 3, false);
        file.binary = new TestBinaryStreamer(Path.of("/source/file.txt"), new byte[]{1, 2, 3});
        TestStreamer target = copyWorker.targetStreamer(file);
        target.binary = new TestBinaryStreamer(target.getPath(), null);
        // the full size file of the target is shared by its binary streamer
        target.binary.fullSize = target.getFullSize();
        target.binary.writeError = new UncheckedIOException(new IOException("disk full"));

        assertThrows(ActionException.class, () -> copyWorker.copyStreamer(new CopyUnit<>(file, target)));

        assertEquals(0, target.binary.fullSizeResets);
        assertEquals(3, target.binary.getFullSize());
    }

    @Test
    public void testTargetFullSizeIsKeptWhenItsCopyIsAborted() throws Exception {
        TargetCopyWorker copyWorker = copyingWorker();
        TestStreamer file = new TestStreamer(Path.of("/source/file.txt"), 3, false);
        file.binary = new TestBinaryStreamer(Path.of("/source/file.txt"), new byte[]{1, 2, 3});
        TestStreamer target = copyWorker.targetStreamer(file);
        target.binary = new TestBinaryStreamer(target.getPath(), null);
        // the full size file of the target is shared by its binary streamer
        target.binary.fullSize = target.getFullSize();
        copyWorker.cancel();

        assertThrows(AbortActionException.class, () -> copyWorker.copyStreamer(new CopyUnit<>(file, target)));

        assertEquals(0, target.binary.fullSizeResets);
        assertEquals(3, target.binary.getFullSize());
    }

    @Test
    public void testDestinationViewListensToTheCopyProgress() throws Exception {
        RecordingDetailsView destinationView = new RecordingDetailsView();
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        TargetCopyWorker copyWorker = new TargetCopyWorker(new CopyActionModel()
            .from(new TestParentStreamer(Path.of("/source")))
            .to(destination, destinationView));
        setField(copyWorker, "preferences", preferences);
        setField(copyWorker, "applicationStatusBar", statusBar);

        copyWorker.registerCopyProgressListener();
        copyWorker.fireProgressUpdated();
        copyWorker.fireProgressFinished();

        assertEquals(List.of("updated", "finished"), destinationView.events);
        assertEquals(List.of("updated", "finished"), statusBar.events);
    }

    @Test
    public void testCopyIsToTheDestinationShownInAViewInTheSameLocation() {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        TargetCopyWorker copyWorker = copyWorkerTo(destination, new RecordingDetailsView(RIGHT));

        assertTrue(copyWorker.isCopyingTo(viewOf(RIGHT, destination)));
        assertTrue(copyWorker.isCopyingTo(viewOf(RIGHT, new TestParentStreamer(Path.of("/destination")))));
        assertFalse(copyWorker.isCopyingTo(viewOf(LEFT, destination)));
        assertFalse(copyWorker.isCopyingTo(viewOf(RIGHT, new TestParentStreamer(Path.of("/other")))));
        assertFalse(copyWorker.isCopyingTo(new RecordingDetailsView(RIGHT)));
        assertFalse(copyWorker.isCopyingTo(null));
        assertFalse(worker.isCopyingTo(viewOf(LEFT, destination)));
    }

    @Test
    public void testReplacedDestinationViewReceivesTheCopyProgress() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        copyWorker.fireProgressUpdated();

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        copyWorker.setDestinationView(newView);
        copyWorker.fireProgressUpdated();
        copyWorker.fireProgressFinished();

        assertEquals(List.of("updated"), oldView.events);
        assertEquals(List.of("updated", "finished"), newView.events);
    }

    @Test
    public void testRecreatedDetailsViewFollowsTheRunningCopyToIt() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        ActionExecutors actionExecutors = runningCopies(copyWorker);

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) destination);
        copyWorker.fireProgressUpdated();

        assertTrue(oldView.events.isEmpty());
        assertEquals(List.of("updated"), newView.events);
    }

    @Test
    public void testReplacedDestinationViewReceivesTheCopiedTargets() {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        TestStreamer firstTarget = new TestStreamer(Path.of("/destination/first.txt"), 1, false);
        TestStreamer secondTarget = new TestStreamer(Path.of("/destination/second.txt"), 2, false);
        copyWorker.copied(firstTarget);

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        copyWorker.setDestinationView(newView);
        copyWorker.copied(secondTarget);

        assertEquals(List.of(firstTarget), oldView.copiedTargets);
        assertEquals(List.of(secondTarget), newView.copiedTargets);
    }

    @Test
    public void testReplacedDestinationViewIsTheDestinationViewOfTheCopy() {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        TargetCopyWorker copyWorker = copyWorkerTo(destination, new RecordingDetailsView(RIGHT));
        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);

        copyWorker.setDestinationView(newView);

        CopyActionModel copyActionModel = (CopyActionModel) copyWorker.getActionModel();
        assertSame(newView, copyActionModel.getDestinationView());
        assertSame(destination, copyActionModel.getDestination());
        assertTrue(copyWorker.isCopyingTo(viewOf(RIGHT, destination)));
    }

    @Test
    public void testRecreatedDetailsViewBecomesTheDestinationViewOfTheRunningCopy() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        ActionExecutors actionExecutors = runningCopies(copyWorker);
        TestStreamer target = new TestStreamer(Path.of("/destination/file.txt"), 1, false);

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) destination);
        copyWorker.copied(target);

        assertSame(newView, ((CopyActionModel) copyWorker.getActionModel()).getDestinationView());
        assertTrue(oldView.copiedTargets.isEmpty());
        assertEquals(List.of(target), newView.copiedTargets);
    }

    @Test
    public void testRecreatedViewOfAnyTypeBecomesTheDestinationViewOfTheRunningCopy() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        ActionExecutors actionExecutors = runningCopies(copyWorker);

        GridView<Streamer<?>> newView = new GridView<>(RIGHT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) destination);
        copyWorker.fireProgressUpdated();

        assertSame(newView, ((CopyActionModel) copyWorker.getActionModel()).getDestinationView());
        // the grid view doesn't show the copy progress
        assertTrue(oldView.events.isEmpty());
    }

    @Test
    public void testCopyIsFromTheSourceShownInAViewInTheSameLocation() {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        TargetCopyWorker copyWorker = new TargetCopyWorker(new CopyActionModel()
            .from(viewOf(LEFT, source))
            .to(new TestParentStreamer(Path.of("/destination")), new RecordingDetailsView(RIGHT)));

        assertTrue(copyWorker.isCopyingFrom(viewOf(LEFT, source)));
        assertTrue(copyWorker.isCopyingFrom(viewOf(LEFT, new TestParentStreamer(Path.of("/source")))));
        assertFalse(copyWorker.isCopyingFrom(viewOf(RIGHT, source)));
        assertFalse(copyWorker.isCopyingFrom(viewOf(LEFT, new TestParentStreamer(Path.of("/other")))));
        assertFalse(copyWorker.isCopyingFrom(null));
        assertFalse(worker.isCopyingFrom(viewOf(LEFT, source)));
    }

    @Test
    public void testRecreatedViewBecomesTheSourceViewOfTheRunningCopy() throws Exception {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        CopyActionModel copyActionModel = new CopyActionModel()
            .from(viewOf(LEFT, source))
            .to(new TestParentStreamer(Path.of("/destination")), new RecordingDetailsView(RIGHT));
        TargetCopyWorker copyWorker = new TargetCopyWorker(copyActionModel);
        ActionExecutors actionExecutors = runningCopies(copyWorker);

        GridView<Streamer<?>> newView = new GridView<>(LEFT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) source);

        assertSame(newView, copyActionModel.getSourceView());
        assertSame(source, copyActionModel.getSource());
    }

    @Test
    public void testReplacedSourceViewOfAMoveReceivesTheDeletedItems() {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        RecordingDetailsView oldView = viewOf(LEFT, source);
        MoveWorkerModel<TestStreamer, TestStreamer> moveWorkerModel = new MoveWorkerModel<>(
            null, oldView.getDeleteWorkerModel());
        TestMoveWorker moveWorker = new TestMoveWorker(new MoveActionModel()
            .from(oldView)
            .to(new TestParentStreamer(Path.of("/destination")), new RecordingDetailsView(RIGHT)),
            moveWorkerModel);
        TestStreamer first = new TestStreamer(Path.of("/source/first.txt"), 1, false);
        TestStreamer second = new TestStreamer(Path.of("/source/second.txt"), 2, false);
        moveWorkerModel.updateDeletedItems(List.of(first));

        RecordingDetailsView newView = viewOf(LEFT, source);
        moveWorker.setSourceView(newView);
        moveWorkerModel.updateDeletedItems(List.of(second));

        assertEquals(List.of(first), oldView.deletedItems);
        assertEquals(List.of(second), newView.deletedItems);
    }

    @Test
    public void testRecreatedViewBecomesTheSourceViewOfTheRunningMove() throws Exception {
        TestParentStreamer source = new TestParentStreamer(Path.of("/source"));
        RecordingDetailsView oldView = viewOf(LEFT, source);
        MoveWorkerModel<TestStreamer, TestStreamer> moveWorkerModel = new MoveWorkerModel<>(
            null, oldView.getDeleteWorkerModel());
        MoveActionModel moveActionModel = new MoveActionModel()
            .from(oldView)
            .to(new TestParentStreamer(Path.of("/destination")), new RecordingDetailsView(RIGHT));
        TestMoveWorker moveWorker = new TestMoveWorker(moveActionModel, moveWorkerModel);
        ActionExecutors actionExecutors = runningCopies(moveWorker, moveActionModel);
        TestStreamer moved = new TestStreamer(Path.of("/source/file.txt"), 1, false);

        RecordingDetailsView newView = new RecordingDetailsView(LEFT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) source);
        moveWorkerModel.updateDeletedItems(List.of(moved));

        assertSame(newView, moveActionModel.getSourceView());
        assertTrue(oldView.deletedItems.isEmpty());
        assertEquals(List.of(moved), newView.deletedItems);
    }

    @Test
    public void testDetailsViewOfAnotherFolderDoesNotFollowTheRunningCopy() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        ActionExecutors actionExecutors = runningCopies(copyWorker);

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) new TestParentStreamer(Path.of("/other")));
        copyWorker.fireProgressUpdated();

        assertEquals(List.of("updated"), oldView.events);
        assertTrue(newView.events.isEmpty());
    }

    @Test
    public void testDetailsViewDoesNotFollowAFinishedCopy() throws Exception {
        TestParentStreamer destination = new TestParentStreamer(Path.of("/destination"));
        RecordingDetailsView oldView = new RecordingDetailsView(RIGHT);
        TargetCopyWorker copyWorker = copyWorkerTo(destination, oldView);
        copyWorker.registerCopyProgressListener();
        ActionExecutors actionExecutors = runningCopies(copyWorker);
        copyWorker.cancel();

        RecordingDetailsView newView = new RecordingDetailsView(RIGHT);
        setViewField(newView, "actionExecutors", actionExecutors);
        newView.setParentStreamer((Streamer) destination);
        copyWorker.fireProgressFinished();

        assertEquals(List.of("finished"), oldView.events);
        assertTrue(newView.events.isEmpty());
    }

    @Test
    public void testCopyWithoutDestinationViewIsNotListenedByAView() {
        worker.registerCopyProgressListener();
        worker.fireProgressUpdated();

        assertEquals(List.of("updated"), statusBar.events);
    }

    @Test
    public void testDetailsViewListensToTheCopies() {
        DetailsView<?> detailsView = new DetailsView<>(LEFT);

        ProgressListener<ProgressModel> listener = detailsView.getCopyProgressListener();

        assertNotNull(listener);
        assertSame(listener, detailsView.getCopyProgressListener());
        // the table is not created yet
        listener.progressUpdated(new CopyProgressModel<>());
        listener.progressFinished(new CopyProgressModel<>());
    }

    /**
     * @return a copy worker from "/source" to "/destination" without expanders and transformers, and without delay
     */
    private static TargetCopyWorker copyingWorker() throws ReflectiveOperationException {
        TargetCopyWorker copyWorker = new TargetCopyWorker(
            new TestParentStreamer(Path.of("/source")),
            new TestParentStreamer(Path.of("/destination")));
        setField(copyWorker, "expanderHandler", new BinaryExpanderHandler(emptyList()));
        setField(copyWorker, "transformBinaryStreamerHandler", new TransformBinaryStreamerHandler(Set.of()));
        setField(copyWorker, "preferences", new TestPreferences());
        return copyWorker;
    }

    private TargetCopyWorker copyWorkerTo(TestParentStreamer destination,
                                          RecordingDetailsView destinationView) {
        TargetCopyWorker copyWorker = new TargetCopyWorker(new CopyActionModel()
            .from(new TestParentStreamer(Path.of("/source")))
            .to(destination, destinationView),
            new CopyWorkerModel<>(destinationView.getCopyWorkerModel()));
        try {
            setField(copyWorker, "preferences", preferences);
            setField(copyWorker, "applicationStatusBar", statusBar);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return copyWorker;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static RecordingDetailsView viewOf(PanelLocation location, TestParentStreamer parentStreamer) {
        RecordingDetailsView view = new RecordingDetailsView(location);
        view.setParentStreamer((Streamer) parentStreamer);
        return view;
    }

    /**
     * @return the action executors with a copy executor running the given copy worker
     */
    private static ActionExecutors runningCopies(TargetCopyWorker copyWorker) {
        return runningCopies(copyWorker, (CopyActionModel) copyWorker.getActionModel());
    }

    private static ActionExecutors runningCopies(CopyWorker<?, ?> copyWorker, CopyActionModel copyActionModel) {
        WorkerExecutor<CopyActionModel, CopyWorker<?, ?>> copyExecutor = new WorkerExecutor<>() {
            @Override
            protected CopyWorker<?, ?> createWorker(CopyActionModel actionModel) {
                return copyWorker;
            }

            @Override
            public String getHandledAction() {
                return "test-copy";
            }
        };
        copyExecutor.execute(copyActionModel);
        return new ActionExecutors(Set.of(copyExecutor));
    }

    private static void setViewField(StreamerView<?> view, String name, Object value)
        throws ReflectiveOperationException {
        Field field = StreamerView.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(view, value);
    }

    private static void setField(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = CopyWorker.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /**
     * Copy worker which can send progress events to its listeners, as the running worker does
     */
    private static class TestCopyWorker extends CopyWorker<Streamer<?>, Streamer<?>> {

        TestCopyWorker() {
            super(new CopyActionModel(), null);
        }

        void fireProgressUpdated() {
            fireProgressListeners(progressListener -> progressListener.progressUpdated(progressModel));
        }

        void fireProgressFinished() {
            fireProgressListeners(progressListener -> progressListener.progressFinished(progressModel));
        }
    }

    /**
     * Preferences with only the "wait-for-copy" preference
     */
    private static class TestPreferences extends Preferences {

        private boolean waitForCopy;

        @Override
        public boolean booleanPreference(String key) {
            return WAIT_FOR_COPY.equals(key) ? waitForCopy : super.booleanPreference(key);
        }
    }

    /**
     * Status bar which only records the progress events it receives
     */
    private static class RecordingStatusBar extends ApplicationStatusBar {

        private final List<String> events = new ArrayList<>();

        private final List<ProgressModel> progressModels = new ArrayList<>();

        RecordingStatusBar() {
            super(null, null, null, null, null);
        }

        @Override
        public void progressStarted(ProgressModel progressModel) {
            record("started", progressModel);
        }

        @Override
        public void progressUpdated(ProgressModel progressModel) {
            record("updated", progressModel);
        }

        @Override
        public void progressFinished(ProgressModel progressModel) {
            record("finished", progressModel);
        }

        private void record(String event, ProgressModel progressModel) {
            events.add(event);
            progressModels.add(progressModel);
        }
    }

    /**
     * Copy worker from a source folder to a destination folder
     */
    private static class TargetCopyWorker extends CopyWorker<TestStreamer, TestStreamer> {

        TargetCopyWorker(TestParentStreamer source, TestParentStreamer destination) {
            this(new CopyActionModel().from(source).to(destination, null));
        }

        TargetCopyWorker(CopyActionModel copyActionModel) {
            this(copyActionModel, null);
        }

        TargetCopyWorker(CopyActionModel copyActionModel, CopyWorkerModel<TestStreamer, TestStreamer> workerModel) {
            super(copyActionModel, workerModel);
        }

        /**
         * Process a copied target, as the running worker does after its copy
         */
        void copied(TestStreamer target) {
            process(List.of(new CopyUnit<>(target, target)));
        }

        /**
         * The test copy worker is not executed.
         */
        @Override
        public void start() {
        }

        ActionModel getActionModel() {
            return actionModel;
        }

        void fireProgressUpdated() {
            fireProgressListeners(progressListener -> progressListener.progressUpdated(progressModel));
        }

        void fireProgressFinished() {
            fireProgressListeners(progressListener -> progressListener.progressFinished(progressModel));
        }

        @Override
        protected TestStreamer targetStreamer(TestStreamer streamerToCopy) {
            return super.targetStreamer(streamerToCopy);
        }

        @Override
        protected void copyStreamer(CopyUnit<TestStreamer, TestStreamer> copyUnit) {
            super.copyStreamer(copyUnit);
        }
    }

    /**
     * Move worker which is not executed
     */
    private static class TestMoveWorker extends MoveWorker<TestStreamer, TestStreamer> {

        TestMoveWorker(MoveActionModel moveActionModel, MoveWorkerModel<TestStreamer, TestStreamer> moveWorkerModel) {
            super(moveActionModel, moveWorkerModel);
        }

        @Override
        public void start() {
        }
    }

    /**
     * Streamer with a size, which keeps its full size, if set, and may have a binary streamer
     */
    private static class TestStreamer implements Streamer<String> {

        private final Path path;

        private final long size;

        private final boolean parent;

        private long fullSize = -1;

        private TestBinaryStreamer binary;

        TestStreamer(Path path, long size, boolean parent) {
            this.path = path;
            this.size = size;
            this.parent = parent;
        }

        @Override
        public Path getPath() {
            return path;
        }

        @Override
        public ParentStreamer<?> getParent() {
            return null;
        }

        @Override
        public Stream<String> stream() {
            return Stream.empty();
        }

        @Override
        public long getSize() {
            return size;
        }

        @Override
        public boolean isParent() {
            return parent;
        }

        @Override
        public long getFullSize() {
            return fullSize >= 0 ? fullSize : size;
        }

        @Override
        public void setFullSize(long fullSize) {
            this.fullSize = fullSize;
        }

        @Override
        public BinaryStreamer binaryStreamer() {
            return binary;
        }
    }

    /**
     * In memory binary streamer, which doesn't exist before it is written,
     * keeps its full size, if set, and counts its full size resets
     */
    private static class TestBinaryStreamer implements BinaryStreamer {

        private final Path path;

        private final byte[] content;

        private final ByteArrayOutputStream written = new ByteArrayOutputStream();

        private RuntimeException writeError;

        private long fullSize = -1;

        private int fullSizeResets;

        TestBinaryStreamer(Path path, byte[] content) {
            this.path = path;
            this.content = content;
        }

        @Override
        public Path getPath() {
            return path;
        }

        @Override
        public ParentStreamer<?> getParent() {
            return null;
        }

        @Override
        public boolean exists() {
            return content != null;
        }

        @Override
        public long getSize() {
            return content != null ? content.length : written.size();
        }

        @Override
        public InputStream inputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public OutputStream outputStream(boolean append) {
            if (writeError != null) {
                throw writeError;
            }
            return written;
        }

        @Override
        public long getFullSize() {
            return fullSize >= 0 ? fullSize : getSize();
        }

        @Override
        public void setFullSize(long fullSize) {
            this.fullSize = fullSize;
        }

        @Override
        public void resetFullSize() {
            fullSize = -1;
            fullSizeResets++;
        }
    }

    /**
     * Folder which creates empty streamers
     */
    private static class TestParentStreamer implements ParentStreamer<TestStreamer> {

        private final Path path;

        private boolean creates = true;

        TestParentStreamer(Path path) {
            this.path = path;
        }

        @Override
        public Path getPath() {
            return path;
        }

        @Override
        public ParentStreamer<?> getParent() {
            return null;
        }

        @Override
        public Stream<TestStreamer> stream() {
            return Stream.empty();
        }

        @Override
        public TestStreamer create(Path path, boolean parent) {
            return creates ? new TestStreamer(path, 0, parent) : null;
        }
    }

    /**
     * Details view which records the copy progress events it receives
     */
    private static class RecordingDetailsView extends DetailsView<Streamer<?>> {

        private final List<String> events = new ArrayList<>();

        private final List<Object> copiedTargets = new ArrayList<>();

        private final List<Object> deletedItems = new ArrayList<>();

        @Override
        public WorkerModel<Streamer<Streamer<?>>> getDeleteWorkerModel() {
            return deletedItems::addAll;
        }

        @Override
        public WorkerModel<Streamer<?>> getCopyWorkerModel() {
            return copiedTargets::addAll;
        }

        RecordingDetailsView() {
            this(LEFT);
        }

        RecordingDetailsView(PanelLocation location) {
            super(location);
        }

        @Override
        public ProgressListener<ProgressModel> getCopyProgressListener() {
            return new ProgressListener<>() {
                @Override
                public void progressUpdated(ProgressModel progressModel) {
                    events.add("updated");
                }

                @Override
                public void progressFinished(ProgressModel progressModel) {
                    events.add("finished");
                }
            };
        }
    }
}
