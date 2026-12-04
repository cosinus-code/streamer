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
import org.cosinus.streamer.ui.action.progress.StreamersProgressModel;
import org.cosinus.swing.action.execute.ActionExecutors;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.context.ApplicationContextInjector;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.cosinus.swing.window.Frame;
import org.cosinus.swing.window.WindowSettings;
import org.cosinus.swing.window.WindowSettingsHandler;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import javax.swing.*;
import java.awt.*;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.stream.Collectors.joining;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

/**
 * The streamers progress dialog shows "preparing" with an indeterminate progress bar
 * while the progress is indeterminate (nothing done yet or total size unknown),
 * then the action name, the current streamer and the progress percent.
 * <p>
 * The dialog is injected through the static application context,
 * so a minimal context with the beans used by the dialog is created.
 * The test needs a display, so it is skipped in a headless environment.
 */
public class StreamersProgressDialogTest {

    private static final String ACTION_ID = "test-action";

    private static final Path STREAMER_PATH = Path.of("/tmp/a.txt");

    private AnnotationConfigApplicationContext context;

    private ApplicationContextInjector contextInjector;

    private final Streamer<byte[]> streamer = new TestStreamer(STREAMER_PATH);

    private Frame frame;

    private StreamersProgressDialog dialog;

    @Before
    public void setUp() throws Exception {
        assumeFalse("The progress dialog needs a display", GraphicsEnvironment.isHeadless());

        // created before the application context, so the frame is not initialized
        frame = onEdt(Frame::new);

        Translator translator = new TestTranslator();
        context = new AnnotationConfigApplicationContext();
        context.registerBean(Translator.class, () -> translator);
        context.registerBean(FormatHandler.class, FormatHandler::new);
        context.registerBean(ApplicationUIHandler.class, () -> new ApplicationUIHandler(translator, emptySet()));
        context.registerBean(ActionExecutors.class, () -> new ActionExecutors(emptySet()));
        context.registerBean(WindowSettingsHandler.class, TestWindowSettingsHandler::new);
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);

        dialog = onEdt(() -> {
            StreamersProgressDialog progressDialog =
                new StreamersProgressDialog(frame, new TestActionModel(), "worker-id");
            // lay out the dialog without showing it, so the labels have their width
            progressDialog.addNotify();
            progressDialog.validate();
            return progressDialog;
        });
    }

    @After
    public void tearDown() throws Exception {
        onEdt(() -> {
            if (dialog != null) {
                dialog.dispose();
            }
            if (frame != null) {
                frame.dispose();
            }
            return null;
        });
        if (contextInjector != null) {
            contextInjector.destroy();
            context.close();
        }
    }

    @Test
    public void testDialogStartsPreparing() throws Exception {
        assertEquals("action_preparing[0]", getActionLabel().getText());
        assertTrue(getProgressBar().isIndeterminate());
    }

    @Test
    public void testPreparingWhileNothingIsDone() throws Exception {
        updateProgress(0, 5, null);

        assertEquals("action_preparing[5]", getActionLabel().getText());
        assertTrue(getProgressBar().isIndeterminate());
    }

    @Test
    public void testPreparingWhileTheTotalSizeIsUnknown() throws Exception {
        updateProgress(2, 0, null);

        assertEquals("action_preparing[0]", getActionLabel().getText());
        assertTrue(getProgressBar().isIndeterminate());
    }

    @Test
    public void testProgressShowsTheActionTheCurrentStreamerAndThePercent() throws Exception {
        updateProgress(2, 5, streamer);

        assertEquals(ACTION_ID, getActionLabel().getText());
        assertEquals(STREAMER_PATH.toString(), getStreamerLabel().getText());
        assertFalse(getProgressBar().isIndeterminate());
        assertEquals(40, getProgressBar().getValue());
    }

    @Test
    public void testProgressWithoutCurrentStreamerKeepsTheStreamerLabel() throws Exception {
        updateProgress(1, 4, null);

        assertEquals(ACTION_ID, getActionLabel().getText());
        assertEquals("", getStreamerLabel().getText());
        assertFalse(getProgressBar().isIndeterminate());
        assertEquals(25, getProgressBar().getValue());
    }

    @Test
    public void testProgressGoesBackToPreparingWhenIndeterminateAgain() throws Exception {
        updateProgress(2, 5, streamer);
        updateProgress(0, 7, null);

        assertEquals("action_preparing[7]", getActionLabel().getText());
        assertTrue(getProgressBar().isIndeterminate());
    }

    private void updateProgress(long progressDone, long progressTotalSize, Streamer<?> currentStreamer)
        throws Exception {
        StreamersProgressModel progressModel = new StreamersProgressModel();
        progressModel.updateProgress(progressDone, progressTotalSize);
        progressModel.setCurrentStreamer(currentStreamer);
        onEdt(() -> {
            dialog.progressUpdated(progressModel);
            return null;
        });
    }

    private JLabel getActionLabel() throws ReflectiveOperationException {
        return getField(ProgressDialog.class, "actionLabel");
    }

    private JLabel getStreamerLabel() throws ReflectiveOperationException {
        return getField(StreamersProgressDialog.class, "lblStreamer");
    }

    private JProgressBar getProgressBar() throws ReflectiveOperationException {
        return getField(StreamersProgressDialog.class, "progressBar");
    }

    @SuppressWarnings("unchecked")
    private <T> T getField(Class<?> declaringClass, String name) throws ReflectiveOperationException {
        Field field = declaringClass.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(dialog);
    }

    private static <T> T onEdt(Supplier<T> supplier) throws InterruptedException, InvocationTargetException {
        AtomicReference<T> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(supplier.get()));
        return result.get();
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

    private static class TestActionModel implements ActionModel {

        @Override
        public String getExecutionId() {
            return "test-execution";
        }

        @Override
        public String getActionId() {
            return ACTION_ID;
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
