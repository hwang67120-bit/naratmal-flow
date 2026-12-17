package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.ui.Messages;
import com.intellij.execution.RunContentExecutor;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.KillableColoredProcessHandler;
import java.nio.charset.StandardCharsets;

public class RunHan extends DumbAwareAction {
    public static final class Trace extends RunHan {}
    public static final class Diagram extends RunHan {}
    public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    public void update(AnActionEvent e){
        var f=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(e.getProject()!=null && f!=null
            && f.isInLocalFileSystem() && f.getFileType()==Han.FileKind.INSTANCE);
    }
    public void actionPerformed(AnActionEvent e){
        var project=e.getProject();
        var f=e.getData(CommonDataKeys.VIRTUAL_FILE);
        if(project==null || f==null || !f.isValid())return;
        var sdk=ProjectRootManager.getInstance(project).getProjectSdk();
        if(sdk==null || sdk.getHomePath()==null){
            Messages.showErrorDialog(project,"프로젝트의 Python 인터프리터를 먼저 선택하세요.","나랏말");return;
        }
        var files=FileDocumentManager.getInstance();
        var doc=files.getDocument(f);
        if(doc==null)return;
        var gaps=Scaffold.gaps(doc.getText());
        if(!gaps.isEmpty()){
            var ed=e.getData(CommonDataKeys.EDITOR);
            if(ed!=null&&ed.getDocument()==doc)NextGap.select(ed,gaps.get(0));
            Messages.showInfoMessage(project,"빈칸이 "+gaps.size()+"개 남았어요. 먼저 채운 뒤 다시 실행하세요.","나랏말 빈칸 연습");
            return;
        }
        files.saveDocument(doc);
        if(files.isDocumentUnsaved(doc)){
            Messages.showErrorDialog(project,"파일을 저장하지 못했어요.","나랏말");return;
        }
        var cmd=new GeneralCommandLine(HanRuntime.command(sdk.getHomePath(),"naratmal","실행",f.getPath()))
            .withWorkDirectory(f.getParent().getPath()).withCharset(StandardCharsets.UTF_8);
        if(this instanceof Trace)cmd.addParameter("--흐름");
        if(this instanceof Diagram)cmd.addParameter("--흐름도");
        try{
            var handler=new KillableColoredProcessHandler(cmd);
            new RunContentExecutor(project,handler).withTitle(f.getName())
                .withActivateToolWindow(true).withFocusToolWindow(false)
                .withStop(()->handler.destroyProcess(),()->!handler.isProcessTerminated()).run();
        }catch(com.intellij.execution.ExecutionException err){
            Messages.showErrorDialog(project,err.getMessage(),"나랏말 실행 오류");
        }
    }
}
