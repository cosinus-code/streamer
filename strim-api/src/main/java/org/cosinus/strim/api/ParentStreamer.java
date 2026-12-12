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

package org.cosinus.strim.api;

import org.cosinus.stream.FlatStreamingSpliterator;
import org.cosinus.stream.FlatStreamingStrategy;
import org.cosinus.stream.StreamingStrategy;

import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static java.util.Optional.ofNullable;
import static org.cosinus.stream.FlatStreamingStrategy.LEVEL_UP_BOTTOM;
import static org.cosinus.stream.StreamingStrategy.NO_STRATEGY;
import static org.cosinus.strim.api.StreamerFilter.ALL_STREAMERS;

public interface ParentStreamer<S extends Streamer> extends Streamer<S> {

    String FOLDER_VIEW_ID = "folder";

    /**
     * Get the flat stream of all sub-streamers
     *
     * @return the flat stream of sub-streamers
     */
    default Stream<S> flatStream() {
        return flatStream(LEVEL_UP_BOTTOM, NO_STRATEGY, ALL_STREAMERS);
    }

    /**
     * Get the flat stream of all sub-streamers
     *
     * @param streamerFilter the filter to apply on the direct children
     * @return the flat stream of sub-streamers
     */
    default Stream<S> flatStream(final StreamerFilter streamerFilter) {
        return flatStream(LEVEL_UP_BOTTOM, NO_STRATEGY, streamerFilter);
    }

    /**
     * Get the flat stream of all sub-streamers
     *
     * @param streamerFilter the filter to apply on the direct children
     * @return the flat stream of sub-streamers
     */
    default Stream<S> flatStream(final StreamingStrategy streamingStrategy,
                                 final StreamerFilter streamerFilter) {
        return flatStream(LEVEL_UP_BOTTOM, streamingStrategy, streamerFilter);
    }

    /**
     * Get the flat stream of all sub-streamers, using a specific tree parsing strategy
     *
     * @param streamerFilter the filter to apply on the direct children
     * @return the flat stream of sub-streamers
     */
    default Stream<S> flatStream(final FlatStreamingStrategy flatStreamingStrategy,
                                 final StreamingStrategy streamingStrategy,
                                 final StreamerFilter streamerFilter) {
        return StreamSupport.stream(
            new FlatStreamingSpliterator<>(
                flatStreamingStrategy,
                streamingStrategy,
                stream().filter(streamerFilter)), false);
    }

    default void execute(Path path) {

    }

    default long getFreeSpace() {
        return 0;
    }

    default long getTotalSpace() {
        return 0;
    }

    @Override
    default boolean isParent() {
        return true;
    }

    default S create(Path path, Streamer<?> source) {
        return create(path, source.isParent());
    }

    default S create(Path path, boolean parent) {
        return null;
    }

    default S createLink(final Path linkPath, final Path targetPath) {
        return null;
    }

    default String getViewId() {
        return FOLDER_VIEW_ID;
    }

    default Path resolveStreamerPath(final ParentStreamer<?> source, final Streamer<?> streamer) {
        Path streamerPath = streamer.getPath();
        Path relativePath = streamerPath.subpath(ofNullable(source.getPath())
                .filter(streamerPath::startsWith)
                .map(Path::getNameCount)
                .orElse(0),
            streamerPath.getNameCount());
        return getPath().resolve(relativePath);
    }
}
