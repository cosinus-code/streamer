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

import lombok.Getter;
import org.cosinus.stream.StreamingStrategy;
import org.cosinus.stream.consumer.StreamConsumer;
import org.cosinus.stream.error.AbortPipelineConsumeException;
import org.cosinus.stream.pipeline.PipelineListener;
import org.cosinus.stream.pipeline.PipelineStrategy;
import org.cosinus.streamer.api.BinaryStreamer;
import org.cosinus.streamer.api.DefaultPipelineStrategy;
import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.api.StreamerFilter;
import org.cosinus.streamer.api.expand.BinaryExpanderHandler;
import org.cosinus.streamer.api.transform.TransformBinaryStreamerHandler;
import org.cosinus.streamer.ui.action.progress.ProgressFormHandler;
import org.cosinus.streamer.ui.view.ApplicationStatusBar;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.error.ActionException;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.preference.Preferences;
import org.cosinus.swing.progress.ProgressListener;
import org.cosinus.swing.progress.ProgressModel;
import org.cosinus.swing.worker.PipelineWorker;
import org.cosinus.swing.worker.Worker;
import org.cosinus.swing.worker.WorkerListener;
import org.cosinus.swing.worker.WorkerModel;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.stream.Stream;

import static java.util.Optional.ofNullable;
import static java.util.function.Predicate.not;
import static org.apache.commons.io.file.PathUtils.getBaseName;
import static org.cosinus.stream.FlatStreamingStrategy.IN_DEPTH;
import static org.cosinus.streamer.ui.preference.StreamerPreferences.WAIT_FOR_COPY;

/**
 * {@link Worker} for copying streamers from a source parent streamer to target parent streamer
 */
public class CopyWorker<S extends Streamer<?>, T extends Streamer<?>>
    extends PipelineWorker<WorkerModel<CopyUnit<S, T>>, CopyUnit<S, T>, CopyProgressModel<S, T>> {

    public static final int COPY_ASYNC_DELAY = 10;

    @Autowired
    protected FormatHandler formatHandler;

    @Autowired
    private BinaryExpanderHandler expanderHandler;

    @Autowired
    private TransformBinaryStreamerHandler transformBinaryStreamerHandler;

    @Autowired
    private Preferences preferences;

    @Autowired
    protected ProgressFormHandler progressFormHandler;

    @Autowired
    private ApplicationStatusBar applicationStatusBar;

    protected final ParentStreamer<S> source;

    protected final ParentStreamer<T> destination;

    @Getter
    protected final StreamerFilter streamerFilter;

    protected final String targetType;

    protected final CopyStrategy copyStrategy;

    private final StreamingStrategy streamingStrategy;

    /**
     * True after the copy was sent to background from its progress dialog
     */
    private volatile boolean runInBackground;

    public CopyWorker(CopyActionModel copyActionModel, WorkerModel<CopyUnit<S, T>> workerModel) {
        super(copyActionModel, workerModel, new CopyProgressModel());
        this.source = (ParentStreamer<S>) copyActionModel.getSource();
        this.destination = (ParentStreamer<T>) copyActionModel.getDestination();
        this.streamerFilter = copyActionModel.getSourceFilter();
        this.targetType = copyActionModel.getTargetType();
        this.copyStrategy = new CopyStrategy();
        this.streamingStrategy = new DefaultPipelineStrategy();
    }

    @Override
    public CopyStrategy getPipelineStrategy() {
        return copyStrategy;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void registerCopyProgressListener() {
        ProgressListener<CopyProgressModel<S, T>> progressListener = preferences.booleanPreference(WAIT_FOR_COPY) ?
            (ProgressListener) progressFormHandler.createCopyProgressDialog(actionModel, getId()) :
            (ProgressListener) applicationStatusBar;
        registerListener(progressListener);
    }

    @Override
    public void preparePipelineOpen(final PipelineStrategy pipelineStrategy,
                                    final PipelineListener<CopyUnit<S, T>> pipelineListener) {
        try (Stream<S> flatStreamers = source.flatStream(IN_DEPTH, streamingStrategy, getStreamerFilter())) {
            flatStreamers
                .filter(not(Streamer::isParent))
                .mapToLong(Streamer::getSize)
                .forEach(size -> updateProgress(progressModel -> {
                    progressModel.addTotalProgress(size);
                    progressModel.setTotalItems(progressModel.getTotalItems() + 1);
                }));
        }

        long freeSpace = destination.getFreeSpace();
        if (progressModel.getProgressPercent() > freeSpace && !copyStrategy.shouldContinueWhenNotEnoughFreeSpace()) {
            throw new AbortPipelineConsumeException("Not enough free space on destination: " +
                formatHandler.formatMemorySize(freeSpace));
        }
    }

    @Override
    public Stream<CopyUnit<S, T>> openPipelineInputStream(PipelineStrategy pipelineStrategy) {
        return source.flatStream(IN_DEPTH, streamingStrategy, getStreamerFilter())
            .map(source -> new CopyUnit<>(source, targetStreamer(source)));
    }

    @Override
    protected StreamConsumer<CopyUnit<S, T>> streamConsumer() {
        return this::copyStreamer;
    }

    protected void copyStreamer(final CopyUnit<S, T> copyUnit) {
        S streamerToCopy = copyUnit.source();
        T streamerToCopyTo = copyUnit.target();
        BinaryStreamer binarySource = transformBinaryStreamerHandler
            .transformToBinaryStreamer(expanderHandler.expandStreamer(streamerToCopy), targetType);
        BinaryStreamer binaryTarget = transformBinaryStreamerHandler
            .transformToBinaryStreamer(expanderHandler.expandStreamer(streamerToCopyTo), targetType);
        if (binarySource != null && binaryTarget != null) {
            try {
                new CopyBinaryPipeline(binarySource, binaryTarget, copyStrategy,
                    new CopyBinaryListener(binarySource, binaryTarget))
                    .openPipeline();
            } catch (IOException | UncheckedIOException ex) {
                throw new ActionException(ex, "act_copy_error", binarySource.getPath(), binaryTarget.getPath());
            }
        } else if (!streamerToCopyTo.exists()) {
            streamerToCopyTo.save();
        }
    }

    protected T targetStreamer(final S streamerToCopy) {
        Path targetPath = getTargetPath(streamerToCopy);
        return destination.create(targetPath, streamerToCopy);
    }

    protected Path getTargetPath(final S streamerToCopy) {
        Path targetPath = destination.resolveStreamerPath(source, streamerToCopy);
        return ofNullable(targetType)
            .map(type -> targetPath.resolveSibling(getBaseName(targetPath) + "." + type))
            .orElse(targetPath);
    }

    @Override
    public void afterPipelineDataSkip(long skippedDataSize) {
        updateProgress(progress -> {
            progress.updateStreamerProgress(skippedDataSize);
            progress.finishStreamerProgress();
        });
    }

    /**
     * Continue the copy in background, after its progress dialog was closed by "Run in background":
     * show its progress in the application status bar and use the background delay.
     * <p>
     * It must be called on the event dispatch thread while the worker is not done.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void runInBackground() {
        runInBackground = true;
        registerListener((ProgressListener) applicationStatusBar);
        applicationStatusBar.progressStarted(progressModel);
    }

    /**
     * @return no delay while the user waits for the copy to finish, otherwise the background delay
     * to keep the application responsive
     */
    @Override
    protected Integer getDelay() {
        return preferences.booleanPreference(WAIT_FOR_COPY) && !runInBackground ? 0 : COPY_ASYNC_DELAY;
    }

    private class CopyBinaryListener implements PipelineListener<byte[]> {

        private final BinaryStreamer source;

        private final BinaryStreamer target;

        public CopyBinaryListener(final BinaryStreamer source,
                                  final BinaryStreamer target) {
            this.source = source;
            this.target = target;
        }

        @Override
        public void beforePipelineOpen() {
            updateProgress(progress -> progress.startStreamerProgress((S) source, (T) target));
        }

        @Override
        public void afterPipelineDataConsume(final byte[] bytes) {
            updateProgress(progress -> progress.updateStreamerProgress(bytes.length));
        }

        @Override
        public void afterPipelineDataSkip(long skippedDataSize) {
            CopyWorker.this.afterPipelineDataSkip(skippedDataSize);
        }

        @Override
        public void afterPipelineClose(boolean pipelineFailed) {
            source.finalizeStreaming();
            target.finalizeStreaming();
            target.finalizeCopy(source);
            updateProgress(CopyProgressModel::finishStreamerProgress);
        }
    }
}
