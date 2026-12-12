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

package org.cosinus.strim.google.drive;

import com.google.api.services.drive.model.File;
import org.cosinus.strim.api.value.TextValue;
import org.cosinus.strim.api.value.Value;
import org.cosinus.swing.format.FormatHandler;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Paths;
import java.util.List;

import static java.util.Arrays.asList;
import static org.cosinus.swing.image.icon.IconProvider.ICON_GOOGLE;

public class GoogleDriveUserStreamer extends GoogleDriveParentStreamer {

    @Autowired
    private GoogleDriveMainStreamer parent;

    @Autowired
    protected FormatHandler formatHandler;

    protected List<Value> details;

    public GoogleDriveUserStreamer(String userId) {
        super(new File(), Paths.get(userId), userId);
        getConnection().ifPresent(connection -> {
            this.totalSpace = connection.getTotalSpace();
            this.freeSpace = connection.getFreeSpace();
        });
    }

    @Override
    public String getIconName() {
        return ICON_GOOGLE;
    }

    @Override
    public GoogleDriveMainStreamer getParent() {
        return parent;
    }

    @Override
    public List<Value> details() {
        init();
        return details;
    }

    @Override
    public void init() {
        if (details == null) {
            details = asList(
                new TextValue(getName()),
                new TextValue(formatHandler.formatMemorySize(getFreeSpace())),
                new TextValue(formatHandler.formatMemorySize(getTotalSpace()))
            );
        }
    }

    public File findFileById(String fileId) {
        return getFromRemote(connection -> connection.findFilesById(fileId));
    }
}
