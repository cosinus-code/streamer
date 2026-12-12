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

import org.junit.Test;

import java.util.List;
import java.util.Optional;

import static org.cosinus.strim.api.meta.MetaStreamer.META_PROTOCOL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class MetaStreamerTest {

    private final MetaStreamer metaStreamer = new MetaStreamer(List.of());

    @Test
    public void findByItsOwnUrlPathReturnsTheMetaStreamer() {
        assertEquals(META_PROTOCOL, metaStreamer.getUrlPath());
        assertSame(metaStreamer, metaStreamer.findByUrlPath(metaStreamer.getUrlPath()).orElse(null));
    }

    @Test
    public void findByUnknownUrlPathIsEmpty() {
        assertEquals(Optional.empty(), metaStreamer.findByUrlPath(META_PROTOCOL + "unknown"));
        assertEquals(Optional.empty(), metaStreamer.findByUrlPath("file:///tmp"));
    }
}
