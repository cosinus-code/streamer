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

package org.cosinus.streamer.ui.view.table.details;

import org.cosinus.streamer.api.Streamable;
import org.cosinus.streamer.ui.view.ViewItem;
import org.junit.Test;

import java.nio.file.Path;

import static org.cosinus.streamer.ui.view.table.details.DetailsCellRenderer.isProgressVisible;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the visibility of the progress bar of the {@link DetailsCellRenderer}:
 * it is visible only for files whose copy is not finished.
 */
public class DetailsCellRendererTest {

    @Test
    public void progressIsVisibleWhileTheCopyIsNotFinished() {
        assertTrue(isProgressVisible(new ViewItem(new TestStreamable(10, 100, false))));
    }

    @Test
    public void progressIsNotVisibleWhenTheCopyIsFinished() {
        assertFalse(isProgressVisible(new ViewItem(new TestStreamable(100, 100, false))));
    }

    @Test
    public void progressIsNotVisibleWithoutFullSize() {
        assertFalse(isProgressVisible(new ViewItem(new TestStreamable(100, -1, false))));
    }

    @Test
    public void progressIsNotVisibleForAFolder() {
        assertFalse(isProgressVisible(new ViewItem(new TestStreamable(10, 100, true))));
    }

    @Test
    public void progressIsNotVisibleForTheTopItem() {
        assertFalse(isProgressVisible(new ViewItem(new TestStreamable(10, 100, false), true)));
    }

    @Test
    public void progressIsNotVisibleWithoutItem() {
        assertFalse(isProgressVisible(null));
    }

    /**
     * Streamable with a size and a full size; a negative full size means no full size is set,
     * so the full size is the size, as for the streamables.
     */
    private static class TestStreamable implements Streamable {

        private final long size;

        private final long fullSize;

        private final boolean parent;

        private TestStreamable(long size, long fullSize, boolean parent) {
            this.size = size;
            this.fullSize = fullSize;
            this.parent = parent;
        }

        @Override
        public Path getPath() {
            return Path.of("/folder/file.txt");
        }

        @Override
        public Streamable getParent() {
            return null;
        }

        @Override
        public long getSize() {
            return size;
        }

        @Override
        public long getFullSize() {
            return fullSize < 0 ? size : fullSize;
        }

        @Override
        public boolean isParent() {
            return parent;
        }
    }
}
