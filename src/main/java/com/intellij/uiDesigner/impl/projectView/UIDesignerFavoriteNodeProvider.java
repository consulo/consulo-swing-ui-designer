// Copyright 2000-2025 JetBrains s.r.o. and contributors. Use of this source code is governed by the Apache 2.0 license.
package com.intellij.uiDesigner.impl.projectView;

import com.intellij.java.language.psi.JavaPsiFacade;
import com.intellij.java.language.psi.PsiClass;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.bookmark.AbstractUrlFavoriteConverter;
import consulo.language.psi.PsiFile;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.project.Project;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public class UIDesignerFavoriteNodeProvider implements AbstractUrlFavoriteConverter {
    private final Project myProject;

    @Inject
    public UIDesignerFavoriteNodeProvider(Project project) {
        myProject = project;
    }

    @Override
    public String getFavoriteTypeId() {
        return "form";
    }

    @Override
    @RequiredReadAction
    public @Nullable Object createBookmarkContext(String url, @Nullable String moduleName) {
        PsiClass classToBind = JavaPsiFacade.getInstance(myProject).findClass(url, GlobalSearchScope.allScope(myProject));
        PsiFile[] files = classToBind == null ? PsiFile.EMPTY_ARRAY : new Form(classToBind).getFormFiles();
        return files.length == 0 ? null : files[0];
    }
}
