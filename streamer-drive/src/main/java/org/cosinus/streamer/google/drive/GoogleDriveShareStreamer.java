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

package org.cosinus.streamer.google.drive;

import com.google.api.services.drive.model.File;
import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.google.drive.model.GoogleDriveShare;
import org.cosinus.streamer.google.drive.model.GoogleDriveShareHandler;
import org.cosinus.streamer.google.drive.permissions.GoogleDrivePermissions;
import org.springframework.beans.factory.annotation.Autowired;

public class GoogleDriveShareStreamer extends GoogleDriveParentStreamer {

    @Autowired
    private GoogleDriveShareHandler googleDriveShareHandler;

    private final GoogleDriveSharesStreamer googleDriveSharesStreamer;

    private final GoogleDriveShare googleDriveShare;

    public GoogleDriveShareStreamer(final GoogleDriveSharesStreamer googleDriveSharesStreamer,
                                    final GoogleDriveShare googleDriveShare) {
        super(new File()
                .setName(googleDriveShare.name())
                .setId(googleDriveShare.id())
                .setShared(true),
            googleDriveSharesStreamer.getPath().resolve(googleDriveShare.name()),
            googleDriveShare.userId());
        this.googleDriveShare = googleDriveShare;
        this.googleDriveSharesStreamer = googleDriveSharesStreamer;
    }

    @Override
    public ParentStreamer<?> getParent() {
        return googleDriveSharesStreamer;
    }

    @Override
    public void save() {
        googleDriveShareHandler.saveGoogleDriveShare(googleDriveShare);
    }

    @Override
    public boolean deleteFile(boolean moveToTrash) {
        return googleDriveShareHandler.deleteGoogleDriveShare(googleDriveShare);
    }

    @Override
    public GoogleDrivePermissions getPermissions() {
        return null;
    }
}
