package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;

public final class Hints extends DumbAwareAction {
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var f=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(e.getProject()!=null && f!=null
            && e.getData(CommonDataKeys.EDITOR)!=null
            && ("han".equalsIgnoreCase(f.getExtension())||"py".equalsIgnoreCase(f.getExtension())));
    }
    @Override public void actionPerformed(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        var project=e.getProject();
        if(project==null||ed==null)return;
        String seed=HintDeck.seed(ed.getSelectionModel().getSelectedText(),ed.getDocument().getText());
        if(seed.isBlank())seed=Learning.goal(project,ed);
        new Window(project,seed).show();
    }
    private static final class Window extends DialogWrapper {
        private final Panel panel;
        Window(Project project,String seed){
            super(project,true,IdeModalityType.MODELESS);
            panel=new Panel(seed);
            setTitle("나랏말 단계별 힌트");
            setCancelButtonText("닫기");
            init();
        }
        @Override protected JComponent createCenterPanel(){return panel;}
        @Override protected Action[] createActions(){return new Action[]{getCancelAction()};}
        @Override public JComponent getPreferredFocusedComponent(){return panel.goal;}
    }
    static final class Panel extends JPanel {
        final JTextArea goal=Scenario.area(3), body=Scenario.area(11);
        final JComboBox<String> stage=new JComboBox<>(HintDeck.STAGES);
        final JLabel title=new JLabel();
        final JButton next=new JButton("힌트 더 보기"), back=new JButton("이전 힌트"),
                      reset=new JButton("모두 접기");
        private HintDeck deck;
        Panel(String seed){
            super(new BorderLayout(0,10));
            var form=new JPanel(new BorderLayout(0,6));
            form.add(new JLabel("만들고 싶은 기능을 적고 막힌 단계를 고르세요."),BorderLayout.NORTH);
            form.add(new JScrollPane(goal),BorderLayout.CENTER);
            var row=new JPanel(new BorderLayout(14,0));
            row.add(stage,BorderLayout.WEST);
            row.add(title,BorderLayout.CENTER);
            form.add(row,BorderLayout.SOUTH);
            add(form,BorderLayout.NORTH);
            body.setEditable(false);
            add(new JScrollPane(body),BorderLayout.CENTER);
            var footer=new JPanel(new BorderLayout());
            footer.add(new JLabel("빈칸은 직접 채워 보세요. 편집 중인 파일은 바뀌지 않아요."),BorderLayout.NORTH);
            var controls=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,4));
            controls.add(reset);controls.add(back);controls.add(next);
            footer.add(controls,BorderLayout.SOUTH);
            add(footer,BorderLayout.SOUTH);
            stage.addActionListener(e->refresh());
            next.addActionListener(e->{deck.more();refresh();});
            back.addActionListener(e->{deck.less();refresh();});
            reset.addActionListener(e->{deck.reset();refresh();});
            goal.setText(seed);
            goal.getDocument().addDocumentListener(new DocumentListener(){
                public void insertUpdate(DocumentEvent e){reload();}
                public void removeUpdate(DocumentEvent e){reload();}
                public void changedUpdate(DocumentEvent e){reload();}
            });
            reload();
        }
        void reload(){
            String text=goal.getText();
            deck=HintDeck.validate(text).isEmpty()?new HintDeck(text):null;
            refresh();
        }
        void refresh(){
            if(deck!=null){
                deck.choose(stage.getSelectedIndex());
                title.setText((deck.level()+1)+" / 3    "+HintDeck.LEVELS[deck.level()]);
                body.setText(deck.text());
            }else{
                title.setText("목표를 입력해 주세요");
                body.setText(HintDeck.validate(goal.getText()));
            }
            body.setCaretPosition(0);
            next.setEnabled(deck!=null&&deck.level()<2);
            back.setEnabled(deck!=null&&deck.level()>0);
            reset.setEnabled(deck!=null);
        }
    }
}
