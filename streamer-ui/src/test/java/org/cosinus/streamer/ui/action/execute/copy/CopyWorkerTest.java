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

import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.ui.view.ApplicationStatusBar;
import org.cosinus.swing.preference.Preferences;
import org.cosinus.swing.progress.ProgressModel;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static java.util.Collections.emptyList;
import static org.cosinus.streamer.ui.action.execute.copy.CopyWorker.COPY_ASYNC_DELAY;
import static org.cosinus.streamer.ui.preference.StreamerPreferences.WAIT_FOR_COPY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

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
}
