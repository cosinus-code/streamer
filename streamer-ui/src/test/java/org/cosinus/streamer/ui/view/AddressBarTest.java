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

package org.cosinus.streamer.ui.view;

import org.cosinus.swing.action.ActionController;
import org.cosinus.swing.context.ApplicationContextInjector;
import org.cosinus.swing.form.Panel;
import org.cosinus.swing.form.control.SimpleButton;
import org.cosinus.swing.form.control.TextField;
import org.cosinus.swing.translate.Translator;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static org.cosinus.streamer.ui.action.GoBackInHistoryAction.GO_BACK_IN_HISTORY_ACTION;
import static org.cosinus.streamer.ui.action.GoForwardInHistoryAction.GO_FORWARD_IN_HISTORY_ACTION;
import static org.cosinus.streamer.ui.action.GoToParentStreamerAction.GO_TO_PARENT_ACTION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the {@link AddressBar} components:
 * they are initialized again when the application frame is reloaded (e.g. on look-and-feel change),
 * which must replace the previous components, not add new ones next to them.
 */
public class AddressBarTest {

    private AnnotationConfigApplicationContext context;

    private ApplicationContextInjector contextInjector;

    private RecordingActionController actionController;

    private AddressBar addressBar;

    @Before
    public void setUp() {
        Translator translator = new TestTranslator();
        ApplicationUIHandler uiHandler = new ApplicationUIHandler(translator, emptySet());
        context = new AnnotationConfigApplicationContext();
        context.registerBean(Translator.class, () -> translator);
        context.registerBean(ApplicationUIHandler.class, () -> uiHandler);
        context.refresh();
        contextInjector = new ApplicationContextInjector(context);

        actionController = new RecordingActionController();
        addressBar = new AddressBar(uiHandler, actionController);
        addressBar.initComponents();
        addressBar.triggerFormUpdate();
    }

    @After
    public void tearDown() {
        contextInjector.destroy();
        context.close();
    }

    @Test
    public void testAddressBarHasTheButtonsAndTheAddress() throws Exception {
        assertComponents();
    }

    @Test
    public void testReinitializedAddressBarHasOnlyTheNewComponents() throws Exception {
        addressBar.initComponents();
        addressBar.triggerFormUpdate();

        assertComponents();
    }

    @Test
    public void testAddressBarCanBeReinitializedManyTimes() throws Exception {
        for (int index = 0; index < 3; index++) {
            addressBar.initComponents();
        }
        addressBar.triggerFormUpdate();

        assertComponents();
    }

    @Test
    public void testReinitializedAddressBarIsLaidOutOnOneRow() throws Exception {
        addressBar.initComponents();
        addressBar.triggerFormUpdate();

        addressBar.setSize(addressBar.getPreferredSize().width + 300, addressBar.getPreferredSize().height);
        addressBar.doLayout();

        Component[] components = addressBar.getComponents();
        for (int index = 1; index < components.length; index++) {
            assertEquals(components[0].getY(), components[index].getY());
            assertTrue(components[index].getX() > components[index - 1].getX());
        }
    }

    @Test
    public void testAddressIsKeptWhenReinitializing() throws Exception {
        addressBar.setAddress("/home/user");

        addressBar.initComponents();

        assertEquals("/home/user", this.<TextField>getField("addressField").getText());
    }

    @Test
    public void testAddressIsSetAfterReinitializing() throws Exception {
        addressBar.initComponents();

        addressBar.setAddress("/tmp");

        assertEquals("/tmp", this.<TextField>getField("addressField").getText());
    }

    @Test
    public void testButtonsRunTheirActionsOnceAfterReinitializing() throws Exception {
        addressBar.initComponents();

        click(getField("backButton"));
        click(getField("nextButton"));
        click(getField("upButton"));

        assertEquals(List.of(GO_BACK_IN_HISTORY_ACTION, GO_FORWARD_IN_HISTORY_ACTION, GO_TO_PARENT_ACTION),
                     actionController.actions);
    }

    /**
     * Check the address bar contains only the back, next and up buttons, then the address panel.
     */
    private void assertComponents() throws ReflectiveOperationException {
        assertEquals(4, addressBar.getComponentCount());
        assertSame(getField("backButton"), addressBar.getComponent(0));
        assertSame(getField("nextButton"), addressBar.getComponent(1));
        assertSame(getField("upButton"), addressBar.getComponent(2));
        Panel addressPanel = getField("addressPanel");
        assertSame(addressPanel, addressBar.getComponent(3));
        assertEquals(1, addressPanel.getComponentCount());
        assertSame(getField("addressField"), addressPanel.getComponent(0));
    }

    /**
     * Click a simple button, which is a label running its action on mouse click.
     */
    private void click(SimpleButton button) {
        button.mouseClicked(new MouseEvent(button, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
    }

    @SuppressWarnings("unchecked")
    private <T> T getField(String name) throws ReflectiveOperationException {
        Field field = AddressBar.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(addressBar);
    }

    private static class RecordingActionController extends ActionController {

        private final List<String> actions = new ArrayList<>();

        private RecordingActionController() {
            super(null, null, emptySet());
        }

        @Override
        public void runAction(String actionId) {
            actions.add(actionId);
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
