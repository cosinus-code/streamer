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

import org.cosinus.swing.error.ErrorHandler;
import org.cosinus.swing.form.Split;
import org.cosinus.swing.listener.SimpleMouseListener;
import org.cosinus.swing.menu.MenuItem;
import org.cosinus.swing.menu.PopupMenu;
import org.springframework.beans.factory.annotation.Autowired;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;

import static java.util.stream.IntStream.range;
import static javax.swing.SwingUtilities.isLeftMouseButton;
import static javax.swing.SwingUtilities.isRightMouseButton;

public class MainSplit extends Split implements ActionListener {

    private static final String MAIN_SPLITTER_NAME = "main-splitter";

    private static final int DEFAULT_DIVIDER_LOCATION = 391;

    @Autowired
    private ErrorHandler errorHandler;

    private PopupMenu splitterPositionMenu;

    public MainSplit() {
        super(MAIN_SPLITTER_NAME, DEFAULT_DIVIDER_LOCATION);
        setKeepRelativeLocationOnResize(true);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        try {
            if (e.getSource() instanceof MenuItem) {
                String key = ((MenuItem) e.getSource()).getActionKey();
                String[] pieces = key.split("-");
                moveSplitter(Integer.parseInt(pieces[pieces.length - 1]));
            }
        } catch (Exception ex) {
            errorHandler.handleError(ex);
        }
    }

    @Override
    public void initComponent() {
        super.initComponent();

        setBorder(null);
        if (divider != null) {
            divider.setBorder(BorderFactory.createMatteBorder(10, 2, 10, 1,
                divider.getBackground()));
        }
        setDividerSize(3);
        setFocusable(false);
    }

    @Override
    protected void initListeners() {
        super.initListeners();
        if (divider != null) {
            splitterPositionMenu = new PopupMenu();
            range(2, 9)
                .map(i -> i * 10)
                .forEach(value -> splitterPositionMenu.add(new MenuItem(this,
                    "popup-splitter-" + value)));

            divider.addMouseListener(new SimpleMouseListener() {
                @Override
                public void mousePressed(MouseEvent event) {
                    if (isRightMouseButton(event)) {
                        splitterPositionMenu.show(divider,
                            event.getX(),
                            event.getY());
                    }
                }

                @Override
                public void mouseReleased(MouseEvent event) {
                    if (isLeftMouseButton(event) && event.getClickCount() == 2) {
                        moveSplitter(50);
                    }
                }
            });
        }
    }

    @Override
    public void translate() {
        if (splitterPositionMenu != null) {
            splitterPositionMenu.translate();
        }
    }
}
