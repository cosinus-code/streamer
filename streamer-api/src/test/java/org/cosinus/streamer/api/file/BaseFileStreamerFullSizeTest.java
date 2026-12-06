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

package org.cosinus.streamer.api.file;

import org.cosinus.streamer.api.ParentStreamer;
import org.cosinus.streamer.api.Streamable;
import org.cosinus.streamer.api.StreamerDelegate;
import org.cosinus.swing.context.ApplicationProperties;
import org.cosinus.swing.context.ApplicationContextInjector;
import org.cosinus.swing.file.FileHandler;
import org.cosinus.swing.format.FormatHandler;
import org.cosinus.swing.file.mimetype.MimeTypeResolver;
import org.cosinus.swing.resource.FilesystemResourceResolver;
import org.cosinus.swing.translate.Translator;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static java.util.Collections.emptyMap;
import static org.cosinus.streamer.api.file.BaseFileStreamer.DETAIL_INDEX_SIZE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the full size of a {@link BaseFileStreamer}:
 * the size the file will have when complete (e.g. while it is copied), or its current size if not set.
 * <p>
 * The full size is saved as text in a file from the "size" folder of the application home folder,
 * which is a temporary folder in these tests, and cached as in the application.
 */
public class BaseFileStreamerFullSizeTest {

    private static final Path FILE_PATH = Path.of("/folder/file.txt");

    @Rule
    public TemporaryFolder home = new TemporaryFolder();

    private AnnotationConfigApplicationContext context;

    private ApplicationContextInjector contextInjector;

    /**
     * The file streamers need a translator for their detail names, the file handlers,
     * and the filesystem resource resolver for the application home folder.
     */
    @Before
    public void setUp() {
        ApplicationProperties applicationProperties = new ApplicationProperties();
        applicationProperties.setHome(home.getRoot().getAbsolutePath());

        context = new AnnotationConfigApplicationContext();
        context.register(CachingConfig.class);
        context.registerBean(ConcurrentMapCacheManager.class, () -> new ConcurrentMapCacheManager());
        context.registerBean(Translator.class, TestTranslator::new);
        context.registerBean(MimeTypeResolver.class, MimeTypeResolver::new);
        context.registerBean(FormatHandler.class, FormatHandler::new);
        context.registerBean(FileHandler.class, () -> new FileHandler(new MimeTypeResolver(), null, null,
            new FilesystemResourceResolver(applicationProperties)));
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);
    }

    @After
    public void tearDown() {
        contextInjector.destroy();
        context.close();
    }

    @Test
    public void testFullSizeIsTheCurrentSizeByDefault() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        assertEquals(10, streamer.getFullSize());

        streamer.size = 20;
        assertEquals(20, streamer.getFullSize());
    }

    @Test
    public void testFullSizeIsTheSetSize() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        streamer.setFullSize(100);

        assertEquals(100, streamer.getFullSize());
        assertEquals(10, streamer.getSize());
    }

    @Test
    public void testFullSizeIsKeptWhileTheSizeGrows() {
        TestFileStreamer streamer = new TestFileStreamer(0);
        streamer.setFullSize(100);

        streamer.size = 50;

        assertEquals(100, streamer.getFullSize());
    }

    @Test
    public void testFullSizeCanBeZero() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        streamer.setFullSize(0);

        assertEquals(0, streamer.getFullSize());
    }

    @Test
    public void testDefaultStreamableIgnoresTheFullSize() {
        Streamable streamable = new Streamable() {
            @Override
            public Path getPath() {
                return Path.of("file");
            }

            @Override
            public Streamable getParent() {
                return null;
            }
        };

        streamable.setFullSize(100);

        assertEquals(streamable.getSize(), streamable.getFullSize());
    }

    @Test
    public void testDelegateSetsTheFullSizeOfTheDelegatedStreamer() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        StreamerDelegate<String, TestFileStreamer> delegate = new StreamerDelegate<>(streamer) {
            @Override
            public Stream<String> stream() {
                return Stream.empty();
            }
        };

        delegate.setFullSize(100);

        assertEquals(100, streamer.getFullSize());
        assertEquals(100, delegate.getFullSize());
    }

    @Test
    public void testFullSizeIsSavedAsTextInTheSizeFolderOfTheApplicationHome() throws Exception {
        TestFileStreamer streamer = new TestFileStreamer(10);

        streamer.setFullSize(100);

        Path fullSizeFile = fullSizeFile(streamer).orElseThrow();
        assertEquals(home.getRoot().toPath().resolve("size"), fullSizeFile.getParent());
        assertTrue(fullSizeFile.getFileName().toString().matches("file\\.txt-[0-9a-f]{16}"));
        assertEquals("100\n" + FILE_PATH.toAbsolutePath(), Files.readString(fullSizeFile));
    }

    @Test
    public void testFullSizeFilesOfFilesWithTheSameNameAreDifferent() {
        TestFileStreamer streamer = new TestFileStreamer(Path.of("/folder/file.txt"), 10);
        TestFileStreamer other = new TestFileStreamer(Path.of("/other/file.txt"), 10);

        streamer.setFullSize(100);
        other.setFullSize(200);

        assertNotEquals(fullSizeFile(streamer), fullSizeFile(other));
        assertEquals(100, streamer.getFullSize());
        assertEquals(200, other.getFullSize());
    }

    @Test
    public void testFullSizeIsReadByAnotherStreamerOfTheSameFile() {
        new TestFileStreamer(10).setFullSize(100);

        assertEquals(100, new TestFileStreamer(10).getFullSize());
    }

    @Test
    public void testFullSizeIsReadFromTheFileSavedBefore() throws Exception {
        TestFileStreamer streamer = new TestFileStreamer(10);
        Path fullSizeFile = fullSizeFile(streamer).orElseThrow();
        Files.createDirectories(fullSizeFile.getParent());
        Files.writeString(fullSizeFile, "300");

        assertEquals(300, streamer.getFullSize());
    }

    @Test
    public void testResetFullSizeDeletesTheFullSizeFile() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(100);
        assertEquals(100, streamer.getFullSize());

        streamer.resetFullSize();

        assertFalse(Files.exists(fullSizeFile(streamer).orElseThrow()));
        assertEquals(10, streamer.getFullSize());
    }

    @Test
    public void testRenamedFileMovesItsFullSizeFile() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(100);
        Path oldFullSizeFile = fullSizeFile(streamer).orElseThrow();
        Path newPath = Path.of("/folder/renamed.txt");

        assertTrue(streamer.rename(newPath));

        assertEquals(newPath, streamer.getPath());
        assertFalse(Files.exists(oldFullSizeFile));
        assertEquals(100, streamer.getFullSize());
        assertEquals(10, new TestFileStreamer(FILE_PATH, 10).getFullSize());
    }

    @Test
    public void testRenamedFolderMovesTheFullSizeFilesOfItsFiles() {
        TestFileStreamer folder = new TestFileStreamer(Path.of("/folder"), 0);
        TestFileStreamer file = new TestFileStreamer(FILE_PATH, 10);
        file.setFullSize(100);

        assertTrue(folder.rename(Path.of("/renamed")));

        assertEquals(10, new TestFileStreamer(FILE_PATH, 10).getFullSize());
        assertEquals(100, new TestFileStreamer(Path.of("/renamed/file.txt"), 10).getFullSize());
    }

    @Test
    public void testDetailedSizeIsTheSizeWithoutFullSize() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        assertEquals(memorySize(10), streamer.getDetailedSize());
    }

    @Test
    public void testDetailedSizeIsTheSizeWhenTheFullSizeIsTheSame() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(10);

        assertEquals(memorySize(10), streamer.getDetailedSize());
    }

    @Test
    public void testDetailedSizeShowsTheFullSizeWhenDifferent() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(2048);

        assertEquals("..." + memorySize(10) + " / " + memorySize(2048), streamer.getDetailedSize());
        assertEquals("Text, ..." + memorySize(10) + " / " + memorySize(2048), streamer.getDescription());
    }

    @Test
    public void testDetailedSizeFollowsTheSizeWhileCopied() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(2048);
        assertEquals("..." + memorySize(10) + " / " + memorySize(2048), streamer.getDetailedSize());

        streamer.size = 1024;
        assertEquals("..." + memorySize(1024) + " / " + memorySize(2048), streamer.getDetailedSize());

        streamer.size = 2048;
        assertEquals(memorySize(2048), streamer.getDetailedSize());
    }

    @Test
    public void testSizeDetailIsTheSizeWithoutFullSize() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        assertEquals(memorySize(10), streamer.details().get(DETAIL_INDEX_SIZE).toString());
    }

    @Test
    public void testSizeDetailFollowsTheSizeWhileCopied() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(2048);
        assertEquals("..." + memorySize(10), streamer.details().get(DETAIL_INDEX_SIZE).toString());

        streamer.size = 1024;
        assertEquals("..." + memorySize(1024), streamer.details().get(DETAIL_INDEX_SIZE).toString());
        assertEquals(1024L, streamer.details().get(DETAIL_INDEX_SIZE).value());

        streamer.size = 2048;
        assertEquals(memorySize(2048), streamer.details().get(DETAIL_INDEX_SIZE).toString());
    }

    @Test
    public void testSizeDetailIsTheSizeAfterTheCopy() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(2048);
        streamer.details();

        streamer.size = 2048;
        streamer.resetFullSize();

        assertEquals(memorySize(2048), streamer.details().get(DETAIL_INDEX_SIZE).toString());
    }

    @Test
    public void testNotRenamedFileKeepsItsFullSizeFile() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(100);
        streamer.renamable = false;

        assertFalse(streamer.rename(Path.of("/folder/renamed.txt")));

        assertEquals(FILE_PATH, streamer.getPath());
        assertEquals(100, streamer.getFullSize());
        assertEquals(10, new TestFileStreamer(Path.of("/folder/renamed.txt"), 10).getFullSize());
    }

    @Test
    public void testDeletedFileDeletesItsFullSizeFile() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(100);
        Path fullSizeFile = fullSizeFile(streamer).orElseThrow();
        assertTrue(Files.exists(fullSizeFile));

        assertTrue(streamer.delete(false));

        assertFalse(Files.exists(fullSizeFile));
        assertEquals(10, streamer.getFullSize());
    }

    @Test
    public void testNotDeletedFileKeepsItsFullSizeFile() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        streamer.setFullSize(100);
        streamer.deletable = false;

        assertFalse(streamer.delete(true));

        assertTrue(Files.exists(fullSizeFile(streamer).orElseThrow()));
        assertEquals(100, streamer.getFullSize());
    }

    @Test
    public void testDeletingAFileWithoutFullSizeFileIsAccepted() {
        TestFileStreamer streamer = new TestFileStreamer(10);

        assertTrue(streamer.delete(false));

        assertFalse(Files.exists(fullSizeFile(streamer).orElseThrow()));
    }

    @Test
    public void testDelegateResetsTheFullSizeOfTheDelegatedStreamer() {
        TestFileStreamer streamer = new TestFileStreamer(10);
        StreamerDelegate<String, TestFileStreamer> delegate = new StreamerDelegate<>(streamer) {
            @Override
            public Stream<String> stream() {
                return Stream.empty();
            }
        };
        streamer.setFullSize(100);

        delegate.resetFullSize();

        assertEquals(10, streamer.getFullSize());
    }

    @Test
    public void testFullSizeIsNotSavedWithoutApplicationHome() {
        contextInjector.destroy();
        context.close();
        context = new AnnotationConfigApplicationContext();
        context.registerBean(Translator.class, TestTranslator::new);
        context.registerBean(MimeTypeResolver.class, MimeTypeResolver::new);
        context.registerBean(FileHandler.class, () -> new FileHandler(new MimeTypeResolver(), null, null));
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);
        TestFileStreamer streamer = new TestFileStreamer(10);

        streamer.setFullSize(100);

        assertFalse(fullSizeFile(streamer).isPresent());
        assertEquals(10, streamer.getFullSize());
        assertEquals(0, home.getRoot().list().length);
    }

    private Optional<Path> fullSizeFile(TestFileStreamer streamer) {
        return context.getBean(FileHandler.class).getFullSizeFile(streamer.getPath());
    }

    @Configuration
    @EnableCaching
    static class CachingConfig {
    }

    private String memorySize(long size) {
        return context.getBean(FormatHandler.class).formatMemorySize(size);
    }

    private static class TestFileStreamer extends BaseFileStreamer<String> {

        private Path path;

        private long size;

        private boolean deletable = true;

        private boolean renamable = true;

        private TestFileStreamer(long size) {
            this(FILE_PATH, size);
        }

        private TestFileStreamer(Path path, long size) {
            this.path = path;
            this.size = size;
        }

        @Override
        public long getSize() {
            return size;
        }

        @Override
        public Path getPath() {
            return path;
        }

        @Override
        public String getTypeDescription() {
            return "Text";
        }

        @Override
        public ParentStreamer<?> getParent() {
            return null;
        }

        @Override
        public Stream<String> stream() {
            return Stream.empty();
        }

        @Override
        public boolean deleteFile(boolean moveToTrash) {
            return deletable;
        }

        @Override
        protected boolean renameFile(Path newPath) {
            if (renamable) {
                path = newPath;
            }
            return renamable;
        }
    }

    private static class TestTranslator implements Translator {

        @Override
        public void init(Locale locale) {
        }

        @Override
        public String translate(String key, Object... parameters) {
            return key;
        }

        @Override
        public Optional<Locale> getLocale() {
            return Optional.empty();
        }

        @Override
        public Map<String, Locale> getAvailableLocales() {
            return emptyMap();
        }
    }
}
