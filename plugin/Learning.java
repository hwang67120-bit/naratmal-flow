package dev.naratmal;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;

public final class Learning extends DumbAwareAction {
    private static final String KEY="dev.naratmal.lesson.v1";
    private static final String TITLE="나랏말 단계별 학습 모드";
    static Lesson load(Project project){
        return Lesson.restore(PropertiesComponent.getInstance(project).getValue(KEY));
    }
    static String goal(Project project,Editor ed){
        String source=ed.getDocument().getText();
        var f=FileDocumentManager.getInstance().getFile(ed.getDocument());
        return load(project).goalFor(f==null?"":f.getUrl(),source);
    }
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(e.getProject()!=null&&file!=null&&file.getFileType()==Han.FileKind.INSTANCE
            &&e.getData(CommonDataKeys.EDITOR)!=null);
    }

    static final class Panel extends JPanel {
        Lesson lesson;
        final JTextArea goal=Scenario.area(3),preview=Scenario.area(11),task=Scenario.area(2);
        final JButton edit=new JButton("목표와 답변 설정"),back=new JButton("이전 단계"),
            next=new JButton("다음 단계"),hint=new JButton("힌트 열기");
        final JComboBox<String> levels=new JComboBox<>(Lesson.NAMES);
        final JCheckBox done=new JCheckBox();
        final JLabel progress=new JLabel();
        Panel(Lesson saved){
            super(new BorderLayout(0,7));
            lesson=saved;
            var header=new JPanel(new BorderLayout(4,6));
            var controls=new JPanel(new FlowLayout(FlowLayout.LEFT,5,0));
            controls.add(back);controls.add(levels);controls.add(next);controls.add(progress);
            header.add(controls,BorderLayout.NORTH);
            var prompt=new JPanel(new BorderLayout(5,0));
            goal.setEditable(false);
            prompt.add(new JScrollPane(goal),BorderLayout.CENTER);
            var buttons=new JPanel(new GridLayout(2,1,0,3));
            buttons.add(edit);buttons.add(hint);
            prompt.add(buttons,BorderLayout.EAST);
            header.add(prompt,BorderLayout.CENTER);
            task.setEditable(false);
            header.add(task,BorderLayout.SOUTH);
            add(header,BorderLayout.NORTH);
            preview.setEditable(false);
            add(new JScrollPane(preview),BorderLayout.CENTER);
            var foot=new JPanel(new GridLayout(0,1));
            foot.add(done);
            foot.add(new JLabel("저장하거나 시작하면 이 프로젝트에 최근 목표 하나와 답변, 스스로 체크한 진도를 기억해요."));
            foot.add(new JLabel("목표나 답변을 바꾸면 새 진도로 시작해요. 기존 풀이 파일은 그대로 남아요."));
            add(foot,BorderLayout.SOUTH);
            levels.addActionListener(e->{
                if(lesson.level()!=levels.getSelectedIndex()){
                    lesson=lesson.choose(levels.getSelectedIndex());refresh();
                }
            });
            back.addActionListener(e->levels.setSelectedIndex(lesson.level()-1));
            next.addActionListener(e->levels.setSelectedIndex(lesson.level()+1));
            done.addActionListener(e->{lesson=lesson.mark(done.isSelected());showProgress();});
            edit.addActionListener(e->editGoal());
            hint.addActionListener(e->JOptionPane.showMessageDialog(this,new Hints.Panel(lesson.goal()),
                "필요한 만큼만 힌트 보기",JOptionPane.PLAIN_MESSAGE));
            refresh();
        }
        void editGoal(){
            var form=new Scenario.Panel(lesson.goal());
            form.tabs.setVisible(false);
            if(JOptionPane.showOptionDialog(this,form,"연습할 목표와 규칙 정하기",JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,null,new Object[]{"적용","취소"},"적용")!=0)return;
            String error=HintDeck.validate(form.source());
            if(!error.isBlank()){JOptionPane.showMessageDialog(this,error);return;}
            lesson=lesson.change(form.source());
            refresh();
        }
        void showProgress(){
            int count=Integer.bitCount(lesson.completed());
            progress.setText(count==4?"4 / 4 · 완주":"완료 "+count+" / 4");
        }
        void refresh(){
            boolean ready=HintDeck.validate(lesson.goal()).isBlank();
            int level=lesson.level();
            levels.setSelectedIndex(level);
            back.setEnabled(level>0);next.setEnabled(level<Lesson.NAMES.length-1);
            hint.setEnabled(ready);done.setEnabled(ready);
            done.setSelected(lesson.done());done.setText(Lesson.CHECKS[level]);
            goal.setText(ready?lesson.goal():"‘목표와 답변 설정’에서 연습할 시나리오를 적어 주세요.");
            goal.setCaretPosition(0);
            task.setText(Lesson.TASKS[level]);task.setCaretPosition(0);
            preview.setText(!ready?"목표를 정하면 이곳에 연습 내용이 나타나요.":level==3?
                "마지막 단계는 빈 파일에서 시작해요.\n코드나 주석을 넣지 않아요.\n\n막히면 우클릭으로 단계별 힌트를 열 수 있어요.":lesson.starter());
            preview.setCaretPosition(0);
            showProgress();
        }
    }

    @Override public void actionPerformed(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        var project=e.getProject();
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        if(ed==null||project==null||file==null)return;
        Lesson saved=load(project);
        String current=goal(project,ed);
        Lesson initial=current.isBlank()||!HintDeck.validate(current).isBlank()?saved:saved.change(current);
        var panel=new Panel(initial);
        var doc=ed.getDocument();
        boolean blank=doc.getText().isBlank()&&doc.isWritable()&&!ed.isViewer();
        var parent=file.getParent();
        boolean canCreate=parent!=null&&parent.isWritable()&&file.isInLocalFileSystem();
        var options=new java.util.ArrayList<String>();
        if(blank)options.add("현재 빈 파일에서 시작");
        if(canCreate)options.add("새 파일에서 시작");
        options.add("진도 저장");options.add("학습 기록 지우기");options.add("취소");
        while(true){
            int choice=JOptionPane.showOptionDialog(ed.getComponent(),panel,TITLE,JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,null,options.toArray(),blank?"현재 빈 파일에서 시작":"진도 저장");
            if(choice<0||ed.isDisposed()||project.isDisposed())return;
            String action=options.get(choice);
            if(action.equals("취소"))return;
            var settings=PropertiesComponent.getInstance(project);
            if(action.equals("학습 기록 지우기")){
                if(JOptionPane.showConfirmDialog(ed.getComponent(),"이 프로젝트의 학습 기록만 지울까요? 풀이 파일은 남아요.",
                    TITLE,JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)settings.unsetValue(KEY);
                return;
            }
            Lesson lesson=panel.lesson;
            if(!HintDeck.validate(lesson.goal()).isEmpty()){panel.editGoal();continue;}
            if(action.equals("진도 저장")){settings.setValue(KEY,lesson.serialize());return;}
            String content=lesson.starter();
            boolean create=action.equals("새 파일에서 시작");
            VirtualFile[] target={file};
            String[] failure={null};
            WriteCommandAction.runWriteCommandAction(project,TITLE,null,()->{
                try{
                    if(create){
                        String prefix="학습"+(lesson.level()+1)+"단계";
                        String name=prefix+".han";
                        for(int n=2;parent.findChild(name)!=null;n++)name=prefix+"_"+n+".han";
                        target[0]=parent.createChildData(this,name);
                    }
                    var dest=create?FileDocumentManager.getInstance().getDocument(target[0]):doc;
                    if(dest==null||!dest.isWritable()||!dest.getText().isBlank()){
                        failure[0]="비어 있는 쓰기 가능한 파일에서 시작하세요.";return;
                    }
                    if(!content.isEmpty())dest.insertString(0,content);
                }catch(IOException ex){failure[0]="새 연습 파일을 만들지 못했어요. "+ex.getMessage();}
            });
            if(failure[0]!=null){Messages.showInfoMessage(project,failure[0],TITLE);return;}
            Lesson started=lesson.level()==3?lesson.bind(target[0].getUrl()):lesson;
            settings.setValue(KEY,started.serialize());
            Editor dest=create?FileEditorManager.getInstance(project).openTextEditor(
                new OpenFileDescriptor(project,target[0]),true):ed;
            if(dest!=null){
                var gaps=Scaffold.gaps(content);
                if(!gaps.isEmpty())NextGap.select(dest,gaps.get(0));
                else dest.getCaretModel().moveToOffset(lesson.level()==2?
                    content.indexOf("# 1. 입력\n")+"# 1. 입력\n".length():0);
            }
            return;
        }
    }
}
