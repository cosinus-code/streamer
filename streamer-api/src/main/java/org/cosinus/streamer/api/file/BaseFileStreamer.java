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

package org.cosinus.streamer.api.file;

import org.cosinus.streamer.api.Streamer;
import org.cosinus.streamer.api.value.DateValue;
import org.cosinus.streamer.api.value.MemoryValue;
import org.cosinus.streamer.api.value.TextValue;
import org.cosinus.streamer.api.value.TranslatableName;
import org.cosinus.streamer.api.value.Value;
import org.cosinus.swing.file.FileHandler;
import org.cosinus.swing.file.mimetype.MimeTypeResolver;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import static java.util.Arrays.asList;
import static java.util.Optional.ofNullable;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static org.cosinus.streamer.api.ParentStreamer.FOLDER_VIEW_ID;
import static org.cosinus.streamer.api.TextStreamer.TEXT_VIEW_ID;
import static org.cosinus.swing.context.ApplicationContextInjector.injectContext;

public abstract class BaseFileStreamer<T> implements Streamer<T> {

    public static final int DETAIL_INDEX_NAME = 0;
    public static final int DETAIL_INDEX_SIZE = 2;

    public static final String BINARY_VIEW_ID = "binary";

    public static final String IMAGE_VIEW_ID = "image";

    @Autowired
    protected FileHandler fileHandler;

    @Autowired
    private MimeTypeResolver mimeTypeResolver;

    protected final List<TranslatableName> detailNames;

    protected List<Value> details;

    /**
     * True if the size detail follows the size of this file while it is being copied.
     */
    private volatile boolean sizeFollowed;

    public BaseFileStreamer() {
        injectContext(this);
        detailNames = TranslatableName.translatableNames(
            DETAIL_KEY_NAME,
            DETAIL_KEY_TYPE,
            DETAIL_KEY_SIZE,
            DETAIL_KEY_TIME);
    }

    @Override
    public String getDescription() {
        return Stream.of(
                getTypeDescription(),
                getDetailedSize())
            .filter(Objects::nonNull)
            .map(Object::toString)
            .filter(not(String::isBlank))
            .collect(joining(", "));
    }

    public String getTypeDescription() {
        return fileHandler.getTypeDescription(getPath(), isParent())
            .orElse("");
    }

    /**
     * Get the detailed size of this file, followed by its full size if they are different
     * (e.g. "...1 MB / 10 MB" while the file is being copied).
     *
     * @return the detailed size
     */
    public String getDetailedSize() {
        return ofNullable(details().get(DETAIL_INDEX_SIZE))
            .map(size -> getSavedFullSize()
                .filter(fullSize -> !fullSize.equals(size.value()))
                .map(fullSize -> size + " / " + new MemoryValue(fullSize))
                .orElseGet(size::toString))
            .orElse(null);
    }

    /**
     * Get the full size saved for this file (e.g. while it is being copied).
     *
     * @return the saved full size, or {@link Optional#empty()} if no full size is saved for this file
     */
    protected Optional<Long> getSavedFullSize() {
        return ofNullable(getPath())
            .map(fileHandler::getFullSize)
            .filter(fullSize -> fullSize >= 0);
    }

    /**
     * Get the size this file will have when complete (e.g. while it is being copied),
     * read by the file handler from the full size file of this file.
     *
     * @return the size this file will have when complete, if set, otherwise its current size
     */
    @Override
    public long getFullSize() {
        return getSavedFullSize()
            .orElseGet(this::getSize);
    }

    /**
     * Set the size this file will have when complete (e.g. while it is being copied),
     * saved by the file handler as text in the full size file of this file.
     *
     * @param fullSize the size this file will have when complete
     */
    @Override
    public void setFullSize(long fullSize) {
        ofNullable(getPath())
            .ifPresent(path -> fileHandler.setFullSize(path, fullSize));
    }

    /**
     * Reset the size this file will have when complete (e.g. when its copy is finished),
     * by deleting the full size file of this file: the full size is the current size again.
     */
    @Override
    public void resetFullSize() {
        ofNullable(getPath())
            .ifPresent(fileHandler::deleteFullSize);
    }

    /**
     * Rename this file, and move its full size file, if any, to the new path when the file is renamed.
     *
     * @param newPath the new path of the file
     * @return true if the file was renamed
     */
    @Override
    public boolean rename(Path newPath) {
        Path path = getPath();
        boolean renamed = renameFile(newPath);
        if (renamed && path != null && newPath != null) {
            fileHandler.moveFullSize(path, newPath);
        }
        return renamed;
    }

    /**
     * Rename this file.
     * <p>
     * By default, the file is not renamed.
     *
     * @param newPath the new path of the file
     * @return true if the file was renamed
     */
    protected boolean renameFile(Path newPath) {
        return false;
    }

    /**
     * Delete this file.
     * <p>
     * By default, the file is not deleted.
     *
     * @param moveToTrash true to move the file to trash, if possible
     * @return true if the file was deleted
     */
    @Override
    public boolean delete(boolean moveToTrash) {
        boolean deleted = deleteFile(moveToTrash);
        if (deleted) {
            resetFullSize();
        }
        return deleted;
    }

    public boolean deleteFile(boolean moveToTrash) {
        return false;
    }

    @Override
    public List<TranslatableName> detailNames() {
        return detailNames;
    }

    @Override
    public List<Value> details() {
        init();
        // while the file is being copied, its size is read each time,
        // and marked as computing until it reaches the full size
        getSavedFullSize()
            .ifPresentOrElse(fullSize -> {
                long size = getSize();
                details.set(DETAIL_INDEX_SIZE, new MemoryValue(size, size != fullSize));
                sizeFollowed = true;
            }, () -> {
                // the copy finished, so the size from the last copy progress is replaced
                if (sizeFollowed) {
                    details.set(DETAIL_INDEX_SIZE, new MemoryValue(getSize(), isSizeComputing()));
                    sizeFollowed = false;
                }
            });
        return details;
    }

    public void init() {
        if (details == null) {
            details = asList(
                new TextValue(getName()),
                new TextValue(getTypeDescription()),
                new MemoryValue(getSize(), isSizeComputing()),
                new DateValue(lastModified()));
        }
    }

    protected boolean isSizeComputing() {
        return false;
    }

    @Override
    public boolean isFile() {
        return true;
    }

    @Override
    public void reset() {
        details = null;
    }

    @Override
    public boolean canRead() {
        return true;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public boolean canDelete() {
        return true;
    }

    @Override
    public String getViewId() {
        return !isParent() ?
            isImageCompatible() ? IMAGE_VIEW_ID :
                isTextCompatible() ? TEXT_VIEW_ID :
                    BINARY_VIEW_ID :
            FOLDER_VIEW_ID;
    }

    public boolean isImageCompatible() {
        return mimeTypeResolver.isImageCompatible(getPath());
    }

    public boolean isTextCompatible() {
        return mimeTypeResolver.isTextCompatible(getPath()) ||
            mimeTypeResolver.hasUnknownMimeType(getPath());
    }

}
