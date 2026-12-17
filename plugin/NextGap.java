package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.editor.*;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.ui.Messages;

public final class NextGap extends DumbAwareAction {
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        var f=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(ed!=null&&f!=null&&f.getFileType()==Han.FileKind.INSTANCE&&
            ed.getDocument().getImmutableCharSequence().toString().startsWith(Scaffold.HEADER));
    }
    static void select(Editor ed,Scaffold.Gap gap){
        ed.getCaretModel().moveToOffset(gap.end());
        ed.getSelectionModel().setSelection(gap.start(),gap.end());
        ed.getScrollingModel().scrollToCaret(ScrollType.MAKE_VISIBLE);
    }
    @Override public void actionPerformed(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        if(ed==null||ed.isDisposed())return;
        var gaps=Scaffold.gaps(ed.getDocument().getText());
        if(gaps.isEmpty()){
            Messages.showInfoMessage(e.getProject(),"빈칸을 모두 채웠어요. Ctrl + Alt + F10으로 결과를 확인하세요.","나랏말");
            return;
        }
        int pos=ed.getSelectionModel().getSelectionEnd();
        select(ed,gaps.stream().filter(g->g.start()>=pos).findFirst().orElse(gaps.get(0)));
    }
}
