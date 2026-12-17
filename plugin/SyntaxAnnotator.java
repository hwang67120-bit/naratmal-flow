package dev.naratmal;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.lang.annotation.*;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;

/** PyCharm re-runs this on committed edits, without starting Python. */
public final class SyntaxAnnotator implements Annotator, DumbAware {
    @Override public void annotate(PsiElement element,AnnotationHolder holder){
        if(!(element instanceof PsiFile file)||file.getFileType()!=Han.FileKind.INSTANCE)return;
        long stamp=file.getModificationStamp();
        for(var issue:SyntaxCheck.inspect(file.getText(),ProgressManager::checkCanceled)){
            var note=holder.newAnnotation(HighlightSeverity.ERROR,issue.message())
                .range(new TextRange(issue.from(),issue.to()));
            if(issue.edit()!=null)note=note.withFix(new Repair(issue.edit(),stamp));
            note.create();
        }
    }
    private record Repair(SyntaxCheck.Edit edit,long stamp) implements IntentionAction,DumbAware {
        public String getFamilyName(){return "나랏말 문법 고치기";}
        public String getText(){return edit.title();}
        public boolean startInWriteAction(){return true;}
        public boolean isAvailable(Project p,Editor editor,PsiFile file){
            return editor!=null && !editor.isDisposed() && editor.getDocument().isWritable()
                && file.getFileType()==Han.FileKind.INSTANCE && file.getModificationStamp()==stamp
                && editor.getDocument().getTextLength()>=edit.to();
        }
        public void invoke(Project p,Editor editor,PsiFile file){
            if(isAvailable(p,editor,file))
                editor.getDocument().replaceString(edit.from(),edit.to(),edit.replacement());
        }
    }
}
