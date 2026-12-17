package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.*;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.ui.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import javax.swing.*;

public class CheckAnswers extends DumbAwareAction {
    public static final class ScenarioReview extends CheckAnswers {}
    public static final class AutoTests extends CheckAnswers {}
    private enum Mode { ANSWERS, REVIEW, TESTS }
    static final String REVIEW="나랏말 시나리오와 작성 코드 비교";
    private static final String TITLE="나랏말 빈칸 검사 및 피드백";
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(ed!=null&&file!=null&&file.getFileType()==Han.FileKind.INSTANCE
            &&(this instanceof ScenarioReview||this instanceof AutoTests||ed.getDocument().getText().startsWith(Scaffold.HEADER)));
    }
    @Override public void actionPerformed(AnActionEvent e){
        var ed=e.getData(CommonDataKeys.EDITOR);
        var project=e.getProject();
        if(ed==null||project==null)return;
        var sdk=ProjectRootManager.getInstance(project).getProjectSdk();
        if(sdk==null||sdk.getHomePath()==null){
            Messages.showInfoMessage(project,"프로젝트의 Python 인터프리터를 선택하세요.",TITLE);return;
        }
        new Window(project,ed,sdk.getHomePath(),this instanceof AutoTests?Mode.TESTS:
            this instanceof ScenarioReview?Mode.REVIEW:Mode.ANSWERS).show();
    }
    record Row(int slot,int line,String status,String note){
        public String toString(){
            String title=slot<0?note.lines().findFirst().orElse("비교"):slot==0?"검사":"빈칸 "+slot;
            return (title.length()>36?title.substring(0,36)+"…":title)+"   ·   "+status+(line>0?"   ·   "+line+"줄":"");
        }
        boolean needsWork(){return List.of("수정","빈칸","문법","빠짐","다름","실패").contains(status);}
    }
    static String encode(String s){
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
    static List<Row> request(ProcessBuilder command,String source)throws Exception{
        String goal=HintDeck.seed(null,source);
        if(!source.startsWith(Scaffold.HEADER)||!HintDeck.validate(goal).isEmpty())
            return List.of(new Row(0,1,"직접 확인","원래 뼈대의 ‘내 목표’ 주석이 필요해요."));
        String template=Scaffold.generate(goal);
        String response=Compare.exchange(command,encode(template)+"\n"+encode(source)+"\n");
        return parse(response);
    }
    static List<Row> review(ProcessBuilder command,String goal,String source)throws Exception{
        var plan=Plan.analyze(goal);
        String data=String.join("\n",encode(MultiPlan.mask(PlanQuestion.read(goal).goal())),
            encode(plan.input()),encode(String.join("\n",plan.steps())),encode(plan.output()),
            encode(Scaffold.generate(goal)),encode(source))+"\n";
        return parse(Compare.exchange(command,data));
    }
    private static List<Row> parse(String response)throws Exception{
        if(response.isBlank())throw new java.io.IOException();
        return response.lines().map(line->{
            String[] fields=line.split("\t",-1);
            return new Row(Integer.parseInt(fields[0]),Integer.parseInt(fields[1]),fields[2],
                new String(Base64.getDecoder().decode(fields[3]),StandardCharsets.UTF_8));
        }).toList();
    }
    static final class Panel extends JPanel {
        final JLabel summary=new JLabel("검사 중…");
        final JTextArea scenario=Scenario.area(3);
        final JList<Row> rows=new JList<>();
        final JTextArea detail=Scenario.area(5);
        final JButton go=new JButton("이 줄로 이동"),again=new JButton("다시 검사");
        final JButton edit=new JButton("시나리오와 답변 보기");
        Panel(){
            super(new BorderLayout(0,8));
            var top=new JPanel(new BorderLayout(0,5));
            scenario.setEditable(false);
            scenario.setVisible(false);
            top.add(scenario,BorderLayout.CENTER);
            top.add(summary,BorderLayout.SOUTH);
            add(top,BorderLayout.NORTH);
            rows.setVisibleRowCount(8);
            rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            rows.addListSelectionListener(e->{
                Row row=rows.getSelectedValue();
                detail.setText(row==null?"":row.note());
                detail.setCaretPosition(0);
                go.setEnabled(row!=null&&row.line()>0);
            });
            add(new JScrollPane(rows),BorderLayout.CENTER);
            detail.setEditable(false);
            var bottom=new JPanel(new BorderLayout());
            bottom.add(new JScrollPane(detail),BorderLayout.CENTER);
            var controls=new JPanel(new FlowLayout(FlowLayout.RIGHT));
            edit.setVisible(false);
            controls.add(edit);controls.add(go);controls.add(again);
            bottom.add(controls,BorderLayout.SOUTH);
            add(bottom,BorderLayout.SOUTH);
            go.setEnabled(false);
        }
        void display(List<Row> items){
            rows.setListData(items.toArray(Row[]::new));
            StringBuilder text=new StringBuilder();
            for(String status:List.of("수정","문법","빠짐","다름","빈칸","찾음","통과","실패","형식 확인","직접 확인")){
                long n=items.stream().filter(r->status.equals(r.status())).count();
                if(n>0)text.append(status).append(" ").append(n).append("   ");
            }
            summary.setText(text.toString());
            items.stream().filter(Row::needsWork).findFirst().ifPresentOrElse(
                row->rows.setSelectedValue(row,true),()->rows.setSelectedIndex(0));
        }
    }
    private static final class Window extends DialogWrapper {
        final Panel panel=new Panel();
        final Editor ed;
        final Project project;
        final String python;
        final boolean reviewing,testing;
        String goal;
        boolean customGoal;
        long stamp;
        SwingWorker<List<Row>,Void> job;
        Window(Project project,Editor editor,String path,Mode mode){
            super(project,true,IdeModalityType.MODELESS);
            ed=editor;python=path;this.project=project;
            reviewing=mode!=Mode.ANSWERS;
            testing=mode==Mode.TESTS;
            goal=reviewing?Learning.goal(project,ed):"";
            setTitle(testing?"나랏말 자동 테스트 · 입력과 결과 비교":reviewing?REVIEW:TITLE);setCancelButtonText("닫기");init();
            panel.edit.setVisible(reviewing);
            panel.scenario.setVisible(reviewing);
            if(reviewing){
                panel.again.setText(testing?"다시 테스트":"다시 비교");
                panel.edit.addActionListener(e->editGoal());
            }
            panel.again.addActionListener(e->refresh());
            panel.go.addActionListener(e->{
                if(ed.isDisposed())return;
                var doc=ed.getDocument();
                if(stamp!=doc.getModificationStamp()){refresh();return;}
                int i=Math.max(0,Math.min(doc.getLineCount()-1,panel.rows.getSelectedValue().line()-1));
                NextGap.select(ed,new Scaffold.Gap(doc.getLineStartOffset(i),doc.getLineEndOffset(i)));
                close(CANCEL_EXIT_CODE);
                ed.getContentComponent().requestFocusInWindow();
            });
            if(reviewing&&goal.isBlank()){
                panel.summary.setText("시나리오와 답변 보기에서 비교할 목표를 적어 주세요.");
                SwingUtilities.invokeLater(()->{if(panel.isShowing())editGoal();});
            }else refresh();
        }
        void editGoal(){
            var form=new Scenario.Panel(goal);
            String action=testing?"테스트 만들기":"비교하기";
            if(JOptionPane.showOptionDialog(panel,form,"시나리오와 답변 · 원본 파일은 그대로 유지돼요",
                JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new Object[]{action,"취소"},action)!=0)return;
            String error=HintDeck.validate(form.source());
            if(!error.isBlank()){panel.summary.setText(error);return;}
            goal=form.source();customGoal=true;refresh();
        }
        @Override protected JComponent createCenterPanel(){return panel;}
        @Override protected Action[] createActions(){return new Action[]{getCancelAction()};}
        @Override protected void dispose(){if(job!=null)job.cancel(true);super.dispose();}
        void refresh(){
            panel.rows.setListData(new Row[0]);panel.go.setEnabled(false);
            if(ed.isDisposed()){panel.summary.setText("편집기가 닫혔어요.");return;}
            var doc=ed.getDocument();
            if(doc.getTextLength()>60000){panel.summary.setText("6만 자 이하의 연습 파일을 사용하세요.");return;}
            stamp=doc.getModificationStamp();
            String source=doc.getText();
            if(reviewing){
                if(!customGoal)goal=Learning.goal(project,ed);
                if(goal.isBlank()){editGoal();return;}
                String error=HintDeck.validate(goal);
                if(!error.isBlank()){panel.summary.setText(error);return;}
                String label=(customGoal?"이번 비교 목표 · ":"파일의 목표 · ")+Plan.tidy(goal);
                panel.scenario.setText(label.length()>100?label.substring(0,100)+"…":label);
                panel.scenario.setCaretPosition(0);
            }
            panel.edit.setEnabled(false);
            panel.again.setEnabled(false);panel.summary.setText(testing?"테스트 입력을 만들고 결과를 확인하고 있어요…":
                reviewing?"시나리오와 코드를 비교하고 있어요…":"작성한 식을 검사하고 있어요…");
            job=new SwingWorker<>(){
                protected List<Row> doInBackground()throws Exception{
                    if(reviewing)return review(new ProcessBuilder(HanRuntime.command(python,
                        testing?"naratmal.autotest":"naratmal.review")),goal,source);
                    return request(new ProcessBuilder(HanRuntime.command(python,"naratmal.grade")),source);
                }
                protected void done(){
                    if(isCancelled())return;
                    panel.edit.setEnabled(true);
                    panel.again.setEnabled(true);
                    if(ed.isDisposed()||doc.getModificationStamp()!=stamp){
                        panel.summary.setText("코드가 바뀌었어요. 다시 검사해 주세요.");return;
                    }
                    try{panel.display(get());}
                    catch(Exception err){panel.summary.setText("검사할 수 없어요. 나랏말 라이브러리와 Python 환경을 확인하세요.");}
                }
            };
            job.execute();
        }
    }
}
