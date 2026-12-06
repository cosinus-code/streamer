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
import org.cosinus.streamer.ui.view.StreamerView;
import org.cosinus.swing.error.ActionException;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.preference.Preferences;
import org.cosinus.swing.progress.ProgressListener;
import org.cosinus.swing.progress.ProgressModel;
import org.cosinus.swing.worker.PipelineWorker;
import org.cosinus.swing.worker.Worker;
import org.cosinus.swing.worker.WorkerModel;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Objects;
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

    /**
     * The progress listener of the view showing the destination of the copy, if any.
     * It is replaced when the destination view is recreated (e.g. after changing the view type).
     */
    private volatile ProgressListener<ProgressModel> destinationViewProgressListener;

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

        // the destination view may show the progress of the copied files
        destinationViewProgressListener = ofNullable(((CopyActionModel) actionModel).getDestinationView())
            .map(StreamerView::getCopyProgressListener)
            .orElse(null);
        registerListener((ProgressListener) new DestinationViewProgressListener());
    }

    /**
     * Check if this copy is to the destination shown in a view:
     * the view is in the same panel location as the destination view of the copy and shows the same destination.
     *
     * @param view the view to check
     * @return true if the copy is to the destination shown in the view
     */
    public boolean isCopyingTo(final StreamerView<?> view) {
        CopyActionModel copyActionModel = (CopyActionModel) actionModel;
        return view != null &&
            copyActionModel.getDestinationView() != null &&
            copyActionModel.getDestination() != null &&
            view.getParentStreamer() != null &&
            copyActionModel.getDestinationView().getCurrentLocation() == view.getCurrentLocation() &&
            Objects.equals(copyActionModel.getDestination().getPath(), view.getParentStreamer().getPath());
    }

    /**
     * Check if this copy is from the source shown in a view:
     * the view is in the same panel location as the source view of the copy and shows the same source.
     *
     * @param view the view to check
     * @return true if the copy is from the source shown in the view
     */
    public boolean isCopyingFrom(final StreamerView<?> view) {
        CopyActionModel copyActionModel = (CopyActionModel) actionModel;
        return view != null &&
            copyActionModel.getSourceView() != null &&
            copyActionModel.getSource() != null &&
            view.getParentStreamer() != null &&
            copyActionModel.getSourceView().getCurrentLocation() == view.getCurrentLocation() &&
            Objects.equals(copyActionModel.getSource().getPath(), view.getParentStreamer().getPath());
    }

    /**
     * Replace the view showing the source of the copy (e.g. when the source view is recreated):
     * the new view receives the content changes and the reload when the copy is finished,
     * instead of the previous source view.
     *
     * @param sourceView the new view showing the source of the copy
     */
    public void setSourceView(final StreamerView<?> sourceView) {
        ((CopyActionModel) actionModel).setSourceView(sourceView);
    }

    /**
     * Replace the view showing the destination of the copy (e.g. when the destination view is recreated):
     * the new view receives the copied targets, the content changes, the reload when the copy is finished,
     * and the copy progress, instead of the previous destination view.
     *
     * @param destinationView the new view showing the destination of the copy
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void setDestinationView(final StreamerView<?> destinationView) {
        ((CopyActionModel) actionModel).setDestinationView(destinationView);
        if (workerModel instanceof CopyWorkerModel copyWorkerModel) {
            // the copied targets go to the current worker model of the view, read when they are copied
            copyWorkerModel.setCopyWorkerModel(items -> ofNullable(destinationView)
                .map(StreamerView::getCopyWorkerModel)
                .ifPresent(viewWorkerModel -> viewWorkerModel.update(items)));
        }
        destinationViewProgressListener = ofNullable(destinationView)
            .map(StreamerView::getCopyProgressListener)
            .orElse(null);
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

    /**
     * Copy a streamer to its target.
     * <p>
     * When the copy is finished successfully, the full size of the target is reset,
     * so that it is its current size again.
     * When the copy fails or is aborted, the full size of the target is kept.
     *
     * @param copyUnit the streamer to copy and its target
     */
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
            // a failed or aborted copy throws an exception, so the copy finished successfully
            resetFullSize(binaryTarget);
        } else if (!streamerToCopyTo.exists()) {
            streamerToCopyTo.save();
        }
    }

    private void resetFullSize(Streamer<?> target) {
        if (target != null) {
            target.resetFullSize();
        }
    }

    /**
     * Create the target streamer of a streamer to copy.
     * <p>
     * The full size of the target is the size of the streamer to copy,
     * so that the target shows its copy progress while it is being copied.
     *
     * @param streamerToCopy the streamer to copy
     * @return the target streamer
     */
    protected T targetStreamer(final S streamerToCopy) {
        Path targetPath = getTargetPath(streamerToCopy);
        T target = destination.create(targetPath, streamerToCopy);
        setFullSize(target, streamerToCopy);
        return target;
    }

    private void setFullSize(Streamer<?> target, Streamer<?> streamerToCopy) {
        if (target != null && !streamerToCopy.isParent()) {
            target.setFullSize(streamerToCopy.getSize());
        }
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

    /**
     * Progress listener which forwards the copy progress to the current destination view progress listener, if any
     */
    private class DestinationViewProgressListener implements ProgressListener<ProgressModel> {

        @Override
        public void progressStarted(ProgressModel progressModel) {
            ofNullable(destinationViewProgressListener)
                .ifPresent(listener -> listener.progressStarted(progressModel));
        }

        @Override
        public void progressUpdated(ProgressModel progressModel) {
            ofNullable(destinationViewProgressListener)
                .ifPresent(listener -> listener.progressUpdated(progressModel));
        }

        @Override
        public void progressFinished(ProgressModel progressModel) {
            ofNullable(destinationViewProgressListener)
                .ifPresent(listener -> listener.progressFinished(progressModel));
        }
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
