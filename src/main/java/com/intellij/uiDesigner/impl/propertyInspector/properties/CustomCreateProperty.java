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

import consulo.navigation.NavigationRunner;
import com.intellij.java.language.psi.*;
import com.intellij.uiDesigner.compiler.AsmCodeGenerator;
import com.intellij.uiDesigner.compiler.Utils;
import com.intellij.uiDesigner.impl.FormEditingUtil;
import com.intellij.uiDesigner.impl.propertyInspector.InplaceContext;
import com.intellij.uiDesigner.impl.propertyInspector.Property;
import com.intellij.uiDesigner.impl.propertyInspector.PropertyEditor;
import com.intellij.uiDesigner.impl.propertyInspector.PropertyRenderer;
import com.intellij.uiDesigner.impl.propertyInspector.editors.BooleanEditor;
import com.intellij.uiDesigner.impl.propertyInspector.renderers.BooleanRenderer;
import com.intellij.uiDesigner.impl.radComponents.RadComponent;
import com.intellij.uiDesigner.lw.IRootContainer;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.ide.ServiceManager;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.FileModificationService;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiFile;
import consulo.language.psi.SmartPointerManager;
import consulo.language.psi.SmartPsiElementPointer;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.language.util.IncorrectOperationException;
import consulo.logging.Logger;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.awt.Messages;
import consulo.ui.ex.awt.UIUtil;
import consulo.uiDesigner.impl.localize.UIDesignerLocalize;
import consulo.undoRedo.CommandProcessor;
import consulo.util.lang.ref.SimpleReference;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.annotation.Nonnull;
import jakarta.inject.Singleton;

import javax.swing.*;
import java.util.List;

/**
 * @author yole
 */
@Singleton
@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
public class CustomCreateProperty extends Property<RadComponent, Boolean>
{
	private static final Logger LOG = Logger.getInstance(CustomCreateProperty.class);

	public static CustomCreateProperty getInstance(Project project)
	{
		return ServiceManager.getService(project, CustomCreateProperty.class);
	}

	private final BooleanRenderer myRenderer = new BooleanRenderer();

	private final BooleanEditor myEditor = new BooleanEditor()
	{
		@Override
		public JComponent getComponent(RadComponent component, Boolean value, InplaceContext inplaceContext)
		{
			JCheckBox result = (JCheckBox) super.getComponent(component, value, inplaceContext);
			boolean customCreateRequired = component.isCustomCreateRequired();
			if(customCreateRequired)
			{
				result.setEnabled(false);
				result.setSelected(true);
			}
			else
			{
				result.setEnabled(true);
			}
			return result;
		}
	};

	public CustomCreateProperty()
	{
		super(null, "Custom Create");
	}

	@Override
    public Boolean getValue(RadComponent component)
	{
		return component.isCustomCreate();
	}

	@Nonnull
    @Override
	public PropertyRenderer<Boolean> getRenderer()
	{
		return myRenderer;
	}

	@Override
    public PropertyEditor<Boolean> getEditor()
	{
		return myEditor;
	}

	@Override
	public boolean appliesToSelection(List<RadComponent> selection)
	{
		if(selection.size() > 1)
		{
			// possible "enabled" state may be different
			for(RadComponent c : selection)
			{
				if(c.isCustomCreateRequired())
				{
					return false;
				}
			}
		}
		return true;
	}

	@Override
    @RequiredUIAccess
    protected void setValueImpl(RadComponent component, Boolean value) throws Exception
	{
		if(value && component.getBinding() == null)
		{
			String initialBinding = BindingProperty.getDefaultBinding(component);
            String binding = Messages.showInputDialog(
				component.getProject(),
                UIDesignerLocalize.customCreateFieldNamePrompt().get(),
                UIDesignerLocalize.customCreateTitle().get(),
                UIUtil.getQuestionIcon(),
				initialBinding,
                new IdentifierValidator(component.getProject())
            );
			if(binding == null)
			{
				return;
			}
			try
			{
				new BindingProperty(component.getProject()).setValue(component, binding);
			}
			catch(Exception e1)
			{
				LOG.error(e1);
			}
		}
		component.setCustomCreate(value);
		if(value)
		{
			IRootContainer root = FormEditingUtil.getRoot(component);
			if(root.getClassToBind() != null && Utils.getCustomCreateComponentCount(root) == 1)
			{
				PsiClass aClass = FormEditingUtil.findClassToBind(component.getModule(), root.getClassToBind());
				if(aClass != null && FormEditingUtil.findCreateComponentsMethod(aClass) == null)
				{
					generateCreateComponentsMethod(aClass);
				}
			}
		}
	}

	public static void generateCreateComponentsMethod(PsiClass aClass)
	{
		PsiFile psiFile = aClass.getContainingFile();
		if(psiFile == null)
		{
			return;
		}
		VirtualFile vFile = psiFile.getVirtualFile();
		if(vFile == null)
		{
			return;
		}
		if(!FileModificationService.getInstance().prepareFileForWrite(psiFile))
		{
			return;
		}

		SimpleReference<SmartPsiElementPointer> refMethod = new SimpleReference<>();
        CommandProcessor.getInstance().newCommand()
            .project(aClass.getProject())
            .inWriteAction()
            .run(() -> {
                PsiElementFactory factory = JavaPsiFacade.getInstance(aClass.getProject()).getElementFactory();
                try
                {
                    PsiMethod method = factory.createMethodFromText(
                        "private void " + AsmCodeGenerator.CREATE_COMPONENTS_METHOD_NAME + "() { \n" +
                            " // TODO: place custom component creation code here \n" +
                            " }",
                        aClass
                    );
                    PsiMethod psiMethod = (PsiMethod) aClass.add(method);
                    refMethod.set(SmartPointerManager.getInstance(aClass.getProject()).createSmartPsiElementPointer(psiMethod));
                    CodeStyleManager.getInstance(aClass.getProject()).reformat(psiMethod);
                }
                catch(IncorrectOperationException e)
                {
                    LOG.error(e);
                }
            });

        if(!refMethod.isNull())
		{
			SwingUtilities.invokeLater(() -> {
                PsiMethod element = (PsiMethod) refMethod.get().getElement();
                if(element != null)
                {
                    PsiCodeBlock body = element.getBody();
                    assert body != null;
                    PsiComment comment = PsiTreeUtil.getChildOfType(body, PsiComment.class);
                    if(comment != null)
                    {
                        NavigationRunner.navigate(comment.getProject(), OpenFileDescriptorFactory.getInstance(comment.getProject()).builder(vFile).offset(comment.getTextOffset()).build(), true);
                    }
                }
            });
		}
	}
}
