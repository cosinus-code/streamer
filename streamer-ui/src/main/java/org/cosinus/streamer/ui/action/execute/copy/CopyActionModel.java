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
import lombok.Setter;
import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.api.StreamerFilter;
import org.cosinus.streamer.ui.view.StreamerView;
import org.cosinus.swing.action.execute.ActionModel;
import org.cosinus.swing.ui.UIModel;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

import static java.util.Optional.ofNullable;
import static java.util.UUID.randomUUID;
import static java.util.function.Predicate.not;
import static org.cosinus.streamer.ui.action.CopyStreamerAction.COPY_STREAMER_ACTION_ID;

/**
 * Encapsulates the model of the copy streamers action
 */
public class CopyActionModel implements ActionModel, UIModel {

    public static final String COPY_TO = "copyTo";

    public static final String COPY_FILTER = "copyFilter";

    public static final String TARGET_TYPE = "targetType";

    public static final Set<String> COPY_KEYS = Set.of(COPY_TO, COPY_FILTER, TARGET_TYPE);

    private final String executionId;

    @Getter
    private StreamerFilter sourceFilter = streamer -> true;

    @Getter
    private List<?> streamersToCopy;

    @Getter
    @Setter
    private StreamerView<?> sourceView;

    @Getter
    private ParentStreamer<?> source;

    @Getter
    @Setter
    private StreamerView<?> destinationView;

    @Getter
    private ParentStreamer<?> destination;

    @Getter
    private Path targetPath;

    @Setter
    @Getter
    private String targetType;

    private String[] targetTypes = new String[0];

    public CopyActionModel() {
        this.executionId = randomUUID().toString();
    }

    public static CopyActionModel copy(List<?> streamersToCopy) {
        return new CopyActionModel()
            .streamers(streamersToCopy);
    }

    public void setTargetPath(Path targetPath) {
        this.targetPath = targetPath;
    }

    public void setTargetPath(String targetPath) {
        setTargetPath(Paths.get(targetPath));
    }

    public void setCopyFilter(String pattern) {
        String regularExpression = !pattern.isBlank() ?
            "^" + pattern
                .replace(".", "\\.")
                .replace("*", ".*") + "$" :
            "";
        sourceFilter = streamer -> streamersToCopy.contains(streamer)
            && (regularExpression.isEmpty() || streamer.getName().matches(regularExpression));

    }

    public CopyActionModel streamers(List<?> streamersToCopy) {
        this.streamersToCopy = streamersToCopy;
        this.sourceFilter = this.streamersToCopy::contains;
        return this;
    }

    public CopyActionModel from(StreamerView<?> sourceView) {
        this.sourceView = sourceView;
        //TODO: to avoid cast
        this.source = (ParentStreamer<?>) sourceView.getParentStreamer();
        return this;
    }

    public CopyActionModel from(ParentStreamer<?> source) {
        this.source = source;
        return this;
    }

    public CopyActionModel to(ParentStreamer<?> destination, StreamerView<?> destinationView) {
        this.destinationView = destinationView;
        this.destination = destination;
        this.targetPath = destination.getPath();
        return this;
    }

    public CopyActionModel to(StreamerView<?> destinationView) {
        this.destinationView = destinationView;
        //TODO: to avoid cast
        this.destination = (ParentStreamer<?>) destinationView.getParentStreamer();
        this.targetPath = destination.getPath();
        return this;
    }

    /**
     * @param targetTypes the formats the streamers can be transformed to, proposed in the copy dialog
     * @return this model
     */
    public CopyActionModel targetTypes(List<String> targetTypes) {
        this.targetTypes = targetTypes.toArray(String[]::new);
        return this;
    }

    public CopyActionModel to(ParentStreamer<?> destination) {
        this.destination = destination;
        this.targetPath = destination.getPath();
        return this;
    }

    @Override
    public Set<String> keys() {
        return COPY_KEYS;
    }

    @Override
    public void putValue(String key, Object value) {
        ofNullable(value)
            .map(Object::toString)
            .filter(not(String::isBlank))
            .ifPresent(text -> {
                if (key.equals(COPY_TO)) {
                    setTargetPath(text);
                } else if (key.equals(COPY_FILTER)) {
                    setCopyFilter(text);
                } else if (key.equals(TARGET_TYPE)) {
                    setTargetType(text);
                }
            });
    }

    @Override
    public Object getValue(String key) {
        return key.equals(COPY_TO) ? getTargetPath().toFile() : null;
    }

    /**
     * The target types start with an empty one, selected by default, to copy without transformation.
     */
    @Override
    public Object[] getValues(String key) {
        if (!key.equals(TARGET_TYPE)) {
            return null;
        }
        String[] values = new String[targetTypes.length + 1];
        values[0] = "";
        System.arraycopy(targetTypes, 0, values, 1, targetTypes.length);
        return values;
    }

    @Override
    public String getExecutionId() {
        return executionId;
    }

    @Override
    public String getActionId() {
        return COPY_STREAMER_ACTION_ID;
    }
}
