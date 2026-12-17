package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.ui.Messages;
import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;
import java.util.EnumMap;

public final class Scenario extends DumbAwareAction {
    static final String TITLE="시나리오로 구현 순서 보기";
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(file!=null && e.getProject()!=null &&
            e.getData(CommonDataKeys.EDITOR)!=null &&
            ("han".equalsIgnoreCase(file.getExtension()) || "py".equalsIgnoreCase(file.getExtension())));
    }
    static JTextArea area(int lines){
        var a=new JTextArea(lines,44);
        a.setLineWrap(true);a.setWrapStyleWord(true);
        a.setMargin(new Insets(7,9,7,9));
        return a;
    }
    static String goalComment(String input){
        String goal=input.strip().lines().map(Plan::tidy).filter(line->!line.isBlank())
            .collect(java.util.stream.Collectors.joining("\n이어지는 목표 — "));
        return "내 목표 — "+goal;
    }
    static String comments(String input){
        String body=goalComment(input)+"\n\n"+Plan.describe(input);
        return "# "+body.replaceAll("\\R","\n# ")+"\n\n";
    }
    private static void watch(javax.swing.text.JTextComponent field,Runnable action){
        field.getDocument().addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){action.run();}
            public void removeUpdate(DocumentEvent e){action.run();}
            public void changedUpdate(DocumentEvent e){action.run();}
        });
    }
    static final class Panel extends JPanel {
        final JTextArea input=area(4),guide=area(13),preview=area(13),functions=area(13);
        final JTabbedPane tabs=new JTabbedPane();
        final JPanel questions=new JPanel();
        final JLabel status=new JLabel();
        final EnumMap<PlanQuestion,JTextField> fields=new EnumMap<>(PlanQuestion.class);
        final JScrollPane scroll=new JScrollPane(questions);
        Panel(String seed){
            super(new BorderLayout(0,6));
            var session=PlanQuestion.read(seed);
            input.setText(session.goal());
            var top=new JPanel(new BorderLayout(0,5));
            top.add(new JLabel("조건과 그때 할 일을 한 줄씩 적어 보세요. 시나리오를 고치면 답변이 초기화돼요."),BorderLayout.NORTH);
            top.add(new JScrollPane(input),BorderLayout.CENTER);
            top.add(status,BorderLayout.SOUTH);
            add(top,BorderLayout.NORTH);
            var middle=new JPanel(new BorderLayout(0,5));
            questions.setLayout(new BoxLayout(questions,BoxLayout.Y_AXIS));
            scroll.setPreferredSize(new Dimension(460,135));
            scroll.getVerticalScrollBar().setUnitIncrement(18);
            middle.add(scroll,BorderLayout.NORTH);
            guide.setEditable(false);
            preview.setEditable(false);
            functions.setEditable(false);
            tabs.addTab("구현 순서",new JScrollPane(guide));
            tabs.addTab("한글 코드 뼈대",new JScrollPane(preview));
            tabs.addTab("기능별 함수",new JScrollPane(functions));
            tabs.addChangeListener(e->refreshPreview());
            middle.add(tabs,BorderLayout.CENTER);
            add(middle,BorderLayout.CENTER);
            add(new JLabel("[추론]은 제안이고 [답변]은 직접 정한 규칙이에요. 빈칸은 [확인]으로 남아요."),BorderLayout.SOUTH);
            rebuild(session);
            watch(input,()->rebuild(new PlanQuestion.Session(input.getText(),java.util.Map.of())));
        }
        void rebuild(PlanQuestion.Session session){
            fields.clear();
            questions.removeAll();
            if(HintDeck.validate(session.goal()).isEmpty()){
                for(String step:Plan.analyze(session.goal()).steps())for(var q:PlanQuestion.values()){
                    if(!step.equals(q.pending())||fields.containsKey(q))continue;
                    var row=new JPanel(new BorderLayout(0,3));
                    row.setBorder(BorderFactory.createEmptyBorder(3,6,4,6));
                    var label=new JLabel(q.prompt);
                    var field=new JTextField(session.answers().getOrDefault(q,""),18);
                    // Enter should advance to the next answer, not accept the whole dialog.
                    field.addActionListener(e->field.transferFocus());
                    fields.put(q,field);
                    label.setLabelFor(field);
                    row.add(label,BorderLayout.NORTH);
                    row.add(field,BorderLayout.CENTER);
                    row.add(new JLabel("예) "+q.example),BorderLayout.EAST);
                    row.setMaximumSize(new Dimension(Integer.MAX_VALUE,row.getPreferredSize().height));
                    questions.add(row);
                    watch(field,this::refresh);
                }
            }
            scroll.setVisible(!fields.isEmpty());
            questions.revalidate();questions.repaint();
            refresh();
        }
        String source(){
            var answers=new EnumMap<PlanQuestion,String>(PlanQuestion.class);
            fields.forEach((q,field)->answers.put(q,field.getText()));
            return new PlanQuestion.Session(input.getText(),answers).save();
        }
        void refresh(){
            String text=source();
            int count=0;
            String error="";
            for(var pair:fields.entrySet()){
                String value=pair.getValue().getText();
                var q=pair.getKey();
                if(!q.rule(value).isEmpty())count++;
                else if(!value.isBlank()&&error.isEmpty())error=value.length()>150?"답변은 150자까지 적어 주세요.":
                    q.key+" 답변이 아직 반영되지 않았어요. 예) "+q.example;
            }
            status.setText(!error.isBlank()?error:fields.isEmpty()?"시나리오에 따라 질문이 여기에 나타나요.":
                "답변 "+count+" / "+fields.size()+"  ·  답을 적으면 아래 구현 순서가 바로 바뀌어요.");
            guide.setText(Plan.describe(text));
            guide.setCaretPosition(0);
            refreshPreview();
        }
        void refreshPreview(){
            if(tabs.getSelectedIndex()==2){
                functions.setText(Scaffold.functions(source()));
                functions.setCaretPosition(0);
                return;
            }
            if(tabs.getSelectedIndex()!=1)return;
            preview.setText(Scaffold.generate(source()));
            preview.setCaretPosition(0);
        }
    }
    @Override public void actionPerformed(AnActionEvent e){
        var project=e.getProject();
        var ed=e.getData(CommonDataKeys.EDITOR);
        if(project==null||ed==null)return;
        var doc=ed.getDocument();
        var selected=ed.getSelectionModel().getSelectedText();
        boolean blank=doc.isWritable()&&!ed.isViewer()&&doc.getText().isBlank();
        String seed=HintDeck.seed(selected,doc.getText());
        if(seed.isBlank())seed=Learning.goal(project,ed);
        var panel=new Panel(seed.length()<=3000?seed:"");
        SwingUtilities.invokeLater(panel.input::requestFocusInWindow);
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        boolean han=blank&&file!=null&&"han".equalsIgnoreCase(file.getExtension());
        Object[] opts=han?new Object[]{"코드 뼈대 넣기","함수로 나눠 넣기","주석으로 넣기","닫기"}:
            blank?new Object[]{"주석으로 넣기","닫기"}:new Object[]{"닫기"};
        int n=JOptionPane.showOptionDialog(ed.getComponent(),panel,TITLE,JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,null,opts,opts[0]);
        if(!blank||n<0||n==opts.length-1||ed.isDisposed()||project.isDisposed())return;
        String text=panel.source();
        if(!HintDeck.validate(text).isEmpty()){
            Messages.showInfoMessage(project,"1~1,500자의 시나리오를 입력해 주세요.",TITLE);return;
        }
        boolean skeleton=han&&n<=1;
        String content=skeleton?(n==1?Scaffold.functions(text):Scaffold.generate(text)):comments(text);
        WriteCommandAction.runWriteCommandAction(project,TITLE,null,()->{
            if(doc.isWritable()&&doc.getText().isBlank()){
                doc.insertString(0,content);
                if(skeleton)Scaffold.gaps(content).stream().findFirst().ifPresent(g->NextGap.select(ed,g));
                else ed.getCaretModel().moveToOffset(doc.getTextLength());
            }
        });
    }
}
