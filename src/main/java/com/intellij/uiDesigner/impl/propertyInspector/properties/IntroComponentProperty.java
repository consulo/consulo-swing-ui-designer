/*
 * Copyright 2000-2009 JetBrains s.r.o.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.intellij.uiDesigner.impl.propertyInspector.properties;

import com.intellij.uiDesigner.impl.FormEditingUtil;
import com.intellij.uiDesigner.impl.SwingProperties;
import com.intellij.uiDesigner.impl.inspections.FormInspectionUtil;
import com.intellij.uiDesigner.impl.propertyInspector.IntrospectedProperty;
import com.intellij.uiDesigner.impl.propertyInspector.PropertyEditor;
import com.intellij.uiDesigner.impl.propertyInspector.PropertyRenderer;
import com.intellij.uiDesigner.impl.propertyInspector.editors.ComponentEditor;
import com.intellij.uiDesigner.impl.propertyInspector.renderers.ComponentRenderer;
import com.intellij.uiDesigner.impl.radComponents.RadComponent;
import com.intellij.uiDesigner.impl.radComponents.RadRootContainer;
import com.intellij.uiDesigner.impl.radComponents.RadScrollPane;
import com.intellij.uiDesigner.impl.snapShooter.SnapshotContext;
import jakarta.annotation.Nonnull;

import javax.swing.*;
import java.lang.reflect.Method;
import java.util.function.Predicate;

/**
 * The value of the property is the string ID of the referenced component.
 *
 * @author yole
 */
public class IntroComponentProperty extends IntrospectedProperty<String> {
    private static final String CLIENT_PROPERTY_KEY_PREFIX = "IntroComponentProperty_";

    private final ComponentRenderer myRenderer = new ComponentRenderer();
    private ComponentEditor myEditor;
    private final Class myPropertyType;
    private final Predicate<RadComponent> myFilter;

    public IntroComponentProperty(
        String name,
        Method readMethod,
        Method writeMethod,
        Class propertyType,
        Predicate<RadComponent> filter,
        boolean storeAsClient
    ) {
        super(name, readMethod, writeMethod, storeAsClient);
        myPropertyType = propertyType;
        myFilter = filter;
    }

    @Nonnull
    @Override
    public PropertyRenderer<String> getRenderer() {
        return myRenderer;
    }

    @Override
    public PropertyEditor<String> getEditor() {
        if (myEditor == null) {
            myEditor = new ComponentEditor(myPropertyType, myFilter);
        }
        return myEditor;
    }

    @Override
    public String getValue(RadComponent component) {
        return (String) component.getDelegee().getClientProperty(CLIENT_PROPERTY_KEY_PREFIX + getName());
    }

    @Override
    protected void setValueImpl(RadComponent component, String value) throws Exception {
        component.getDelegee().putClientProperty(CLIENT_PROPERTY_KEY_PREFIX + getName(), value);
        if (getName().equals(SwingProperties.LABEL_FOR) && !component.isLoadingProperties() && component.getModule() != null) {
            updateLabelForBinding(component);
        }
    }

    void updateLabelForBinding(RadComponent component) {
        String value = getValue(component);
        String text = FormInspectionUtil.getText(component.getModule(), component);
        if (text != null && value != null) {
            RadRootContainer root = (RadRootContainer) FormEditingUtil.getRoot(component);
            if (root != null) {
                RadComponent valueComponent = (RadComponent) FormEditingUtil.findComponent(root, value);
                if (valueComponent != null) {
                    if (valueComponent instanceof RadScrollPane scrollPane && scrollPane.getComponentCount() == 1) {
                        valueComponent = scrollPane.getComponent(0);
                    }
                    BindingProperty.checkCreateBindingFromText(valueComponent, text);
                }
            }
        }
    }

    @Override
    public void resetValue(RadComponent component) throws Exception {
        setValue(component, null);
        markTopmostModified(component, false);
    }

    @Override
    public void importSnapshotValue(SnapshotContext context, JComponent component, RadComponent radComponent) {
        Object value;
        try {
            value = myReadMethod.invoke(component, EMPTY_OBJECT_ARRAY);
        }
        catch (Exception ignore) {
            return;
        }
        if (value instanceof JComponent jComponent) {
            context.registerComponentProperty(component, getName(), jComponent);
        }
    }
}
