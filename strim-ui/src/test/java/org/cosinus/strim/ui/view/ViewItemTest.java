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

package org.cosinus.strim.ui.view;

import org.cosinus.strim.api.Streamable;
import org.junit.Test;

import java.nio.file.Path;

import static org.junit.Assert.assertEquals;

/**
 * Unit tests for {@link ViewItem}.
 */
public class ViewItemTest {

    @Test
    public void descriptionFollowsTheStreamable() {
        TestStreamable streamable = new TestStreamable();
        streamable.description = "Text, 1 K / 2 K";
        ViewItem item = new ViewItem(streamable);

        streamable.description = "Text, 2 K";

        assertEquals("Text, 2 K", item.getDescription());
    }

    private static class TestStreamable implements Streamable {

        private String description;

        @Override
        public Path getPath() {
            return Path.of("/folder/file.txt");
        }

        @Override
        public Streamable getParent() {
            return null;
        }

        @Override
        public String getDescription() {
            return description;
        }
    }
}
