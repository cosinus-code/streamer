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

package org.cosinus.strim.ui.action;

import org.cosinus.strim.ui.view.StreamerViewHandler;
import org.cosinus.swing.action.ChangePreferenceAction;
import org.cosinus.swing.preference.Preferences;
import org.cosinus.swing.preference.PreferencesProvider;
import org.cosinus.swing.ui.ApplicationUIHandler;
import org.springframework.stereotype.Component;

import javax.swing.*;
import java.util.Optional;

import static java.awt.event.KeyEvent.VK_H;

import static org.cosinus.strim.ui.preference.StreamerPreferences.SHOW_HIDDEN;

@Component
public class ShowHiddenAction extends ChangePreferenceAction {

    private static final String MENU_SHOW_HIDDEN = "menu-view-hidden";

    protected final StreamerViewHandler streamerViewHandler;

    private final ApplicationUIHandler uiHandler;

    public ShowHiddenAction(Preferences preferences,
                            PreferencesProvider preferencesProvider,
                            StreamerViewHandler streamerViewHandler,
                            ApplicationUIHandler uiHandler) {
        super(preferences, preferencesProvider);
        this.streamerViewHandler = streamerViewHandler;
        this.uiHandler = uiHandler;
    }

    @Override
    protected String getPreferenceName() {
        return SHOW_HIDDEN;
    }

    @Override
    protected Object getPreferenceNewValue() {
        return !preferences.booleanPreference(SHOW_HIDDEN);
    }

    @Override
    protected void apply() {
        streamerViewHandler.reloadViews();
    }

    @Override
    public String getIconName() {
        return "view-hidden";
    }

    @Override
    public String getId() {
        return MENU_SHOW_HIDDEN;
    }

    @Override
    public Optional<Boolean> getSelectedState() {
        return Optional.of(preferences.booleanPreference(SHOW_HIDDEN));
    }

    @Override
    public Optional<KeyStroke> getKeyStroke() {
        return Optional.of(uiHandler.getControlDownKeyStroke(VK_H));
    }

}
