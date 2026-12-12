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

package org.cosinus.strim.api.meta;

import lombok.Getter;
import org.cosinus.strim.api.ParentStreamer;
import org.cosinus.strim.api.Streamer;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.Optional;

import static java.util.Optional.ofNullable;

public abstract class MainStreamer<S extends Streamer<?>> implements ParentStreamer<S>, StreamerFinder {

    private MetaStreamer parent;

    @Getter
    private String name;

    private Path path;

    public void setName(String name) {
        this.name = name;
        this.path = Paths.get(name);
    }

    public void setParent(MetaStreamer parent) {
        this.parent = parent;
    }

    @Override
    public MetaStreamer getParent() {
        return parent;
    }

    @Override
    public Path getPath() {
        return path;
    }

    @Override
    public Optional<Streamer<?>> findByPath(Path path) {
        return Objects.equals(path, getPath()) ? Optional.of(this) : Optional.empty();
    }

    @Override
    public boolean isCompatible(String urlPath) {
        return urlPath.startsWith(getProtocol());
    }

    @Override
    public Optional<Streamer<?>> findByUrlPath(String urlPath) {
        return urlToPath(urlPath)
            .map(path -> findByPath(path)
                .orElse(this));
    }

    public Optional<Path> urlToPath(String urlPath) {
        return ofNullable(urlPath)
            .filter(path -> path.startsWith(getProtocol()))
            .map(path -> path.substring(getProtocol().length()))
            .map(Paths::get);
    }

    /**
     * A main streamer is the ancestor of the streamers having its protocol,
     * and also of the streamers having an url path starting with its protocol,
     * like the expanded streamers (a gpx streamer has its own protocol, but the url path of its file).
     */
    @Override
    public boolean isAncestorFor(Streamer<?> streamer) {
        return getProtocol().equals(streamer.getProtocol()) ||
            ofNullable(streamer.getUrlPath())
                .map(urlPath -> urlPath.startsWith(getProtocol()))
                .orElse(false);
    }
}
