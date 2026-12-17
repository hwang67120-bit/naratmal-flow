package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

public final class Compare extends DumbAwareAction {
    static final String TITLE="한글과 파이썬 나란히 보기";
    @Override public ActionUpdateThread getActionUpdateThread(){return ActionUpdateThread.BGT;}
    @Override public void update(AnActionEvent e){
        var file=e.getData(CommonDataKeys.VIRTUAL_FILE);
        e.getPresentation().setEnabledAndVisible(e.getProject()!=null && file!=null &&
            e.getData(CommonDataKeys.EDITOR)!=null && file.getFileType()==Han.FileKind.INSTANCE);
    }
    @Override public void actionPerformed(AnActionEvent e){
        var editor=e.getData(CommonDataKeys.EDITOR);
        var project=e.getProject();
        if(project==null||editor==null)return;
        var sdk=ProjectRootManager.getInstance(project).getProjectSdk();
        if(sdk==null||sdk.getHomePath()==null){
            Messages.showInfoMessage(project,"프로젝트의 Python 인터프리터를 선택하세요.",TITLE);
            return;
        }
        new Window(project,editor,sdk.getHomePath()).show();
    }
    record Result(String header,String[] code,String[] notes,String error,int row){}
    private static String decode(String value){
        return new String(Base64.getDecoder().decode(value),StandardCharsets.UTF_8);
    }
    static Result parse(String data,int count)throws IOException{
        String[] lines=data.split("\\R");
        String[] first=lines[0].split("\t",-1);
        if(first.length==3&&first[0].equals("ERR"))
            return new Result("",new String[0],new String[0],decode(first[2]),Integer.parseInt(first[1])-1);
        if(first.length!=2||!first[0].equals("OK")||lines.length!=count+1)
            throw new IOException("잘못된 비교 응답");
        String[] code=new String[count],notes=new String[count];
        for(int i=0;i<count;i++){
            String[] fields=lines[i+1].split("\t",-1);
            if(fields.length!=2)throw new IOException("잘못된 줄 정보");
            code[i]=decode(fields[0]);notes[i]=decode(fields[1]);
        }
        return new Result(decode(first[1]),code,notes,"",-1);
    }
    static Result convert(String python,String source)throws Exception{
        // No source on the command line, no project imports or temporary source files.
        return request(new ProcessBuilder(HanRuntime.command(python,"naratmal.compare")),source);
    }
    static Result request(ProcessBuilder builder,String source)throws Exception{
        return parse(exchange(builder,source),source.split("\n",-1).length);
    }
    static String exchange(ProcessBuilder builder,String source)throws Exception{
        var process=builder.redirectError(ProcessBuilder.Redirect.DISCARD).start();
        var timer=new java.util.Timer(true);
        timer.schedule(new java.util.TimerTask(){
            @Override public void run(){process.destroyForcibly();}
        },12000);
        try{
            try(var input=process.getOutputStream()){input.write(source.getBytes(StandardCharsets.UTF_8));}
            String response;
            try(var output=process.getInputStream()){
                response=new String(output.readAllBytes(),StandardCharsets.UTF_8);
            }
            if(!process.waitFor(1,TimeUnit.SECONDS)||process.exitValue()!=0)throw new IOException();
            return response;
        }finally{
            timer.cancel();
            if(process.isAlive())process.destroyForcibly();
        }
    }

    private static final class Window extends DialogWrapper {
        private final Panel panel=new Panel();
        private final Editor editor;
        private final String python;
        private SwingWorker<Result,Void> job;
        Window(Project project,Editor editor,String python){
            super(project,true,IdeModalityType.MODELESS);
            this.editor=editor;this.python=python;
            setTitle(TITLE);setCancelButtonText("닫기");init();
            panel.refresh.addActionListener(e->refresh());
            refresh();
        }
        @Override protected JComponent createCenterPanel(){return panel;}
        @Override protected Action[] createActions(){return new Action[]{getCancelAction()};}
        @Override protected void dispose(){
            if(job!=null)job.cancel(true);
            super.dispose();
        }
        void refresh(){
            if(editor.isDisposed()){panel.message("원본 편집기가 닫혔어요.");return;}
            var doc=editor.getDocument();
            if(doc.getTextLength()>500000){panel.message("한 번에 50만 자 이하의 파일을 비교하세요.");return;}
            String source=doc.getText();
            int line=editor.getCaretModel().getLogicalPosition().line;
            panel.message("파이썬 문법으로 바꾸고 있어요…");
            panel.refresh.setEnabled(false);
            job=new SwingWorker<>(){
                protected Result doInBackground()throws Exception{return convert(python,source);}
                protected void done(){
                    if(isCancelled())return;
                    panel.refresh.setEnabled(true);
                    try{panel.display(source,get(),line);}
                    catch(Exception err){panel.message("비교할 수 없어요. 프로젝트의 Python 환경에 비교 기능이 포함된 나랏말 라이브러리가 있는지 확인하세요.");}
                }
            };
            job.execute();
        }
    }
    static final class Panel extends JPanel {
        final JButton refresh=new JButton("현재 코드로 새로고침"),copy=new JButton("파이썬 코드 복사");
        final JTextArea note=Scenario.area(4);
        final JLabel status=new JLabel();
        final JTable rows=new JTable();
        private String[] details={};
        private String fullCode="";
        Panel(){
            super(new BorderLayout(0,8));
            var top=new JPanel(new BorderLayout(8,0));
            top.add(status,BorderLayout.CENTER);
            var buttons=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,0));
            buttons.add(refresh);buttons.add(copy);top.add(buttons,BorderLayout.EAST);
            add(top,BorderLayout.NORTH);
            rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            rows.setRowHeight(Math.max(27,rows.getRowHeight()+6));
            rows.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));
            rows.getTableHeader().setReorderingAllowed(false);
            rows.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            rows.setDefaultRenderer(Object.class,new DefaultTableCellRenderer(){
                @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean selected,boolean focus,int r,int c){
                    super.getTableCellRendererComponent(t,"",selected,focus,r,c);
                    putClientProperty("html.disable",Boolean.TRUE);
                    setText(String.valueOf(v).replace("\t","    "));
                    return this;
                }
            });
            var scroll=new JScrollPane(rows);
            scroll.setPreferredSize(new Dimension(885,365));
            add(scroll,BorderLayout.CENTER);
            note.setEditable(false);
            var bottom=new JPanel(new BorderLayout(0,5));
            bottom.add(new JScrollPane(note),BorderLayout.CENTER);
            bottom.add(new JLabel("행을 선택하면 바뀐 표현을 설명해요. print는 참·거짓·없음을 True·False·None으로 표시해요."),BorderLayout.SOUTH);
            add(bottom,BorderLayout.SOUTH);
            rows.getSelectionModel().addListSelectionListener(e->{
                int r=rows.getSelectedRow();
                if(r>=0&&r<details.length){
                    note.setText((r+1)+"줄   "+(details[r].isBlank()?"이 줄은 그대로 사용해요.":details[r]));
                    if(rows.getFontMetrics(rows.getFont()).stringWidth(rows.getValueAt(r,1).toString())>380)
                        note.append("\n"+rows.getValueAt(r,1)+"\n"+rows.getValueAt(r,2));
                    note.setCaretPosition(0);
                }
            });
            copy.addActionListener(e->Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(fullCode),null));
            message("");
        }
        void message(String text){
            status.setText(text);note.setText("");details=new String[0];fullCode="";
            copy.setEnabled(false);rows.setModel(new DefaultTableModel());
        }
        String code(){return fullCode;}
        void display(String source,Result result,int cursor){
            String[] original=source.split("\n",-1);
            boolean error=!result.error.isEmpty();
            int selected=error?result.row:cursor;
            details=error?new String[original.length]:result.notes;
            if(error){
                java.util.Arrays.fill(details,"오류가 있는 줄을 고친 뒤 새로고침하세요.");
                details[selected]=result.error;
            }
            var model=new DefaultTableModel(new String[]{"줄","나랏말 (.han)","파이썬 (.py)"},0){
                @Override public boolean isCellEditable(int r,int c){return false;}
            };
            for(int i=0;i<original.length;i++){
                String value=error?(i==selected?"← 이 줄을 확인하세요":""):result.code[i];
                model.addRow(new Object[]{i+1,original[i],value});
            }
            rows.setModel(model);
            var columns=rows.getColumnModel();
            columns.getColumn(0).setPreferredWidth(55);
            columns.getColumn(1).setPreferredWidth(400);
            columns.getColumn(2).setPreferredWidth(400);
            selected=Math.max(0,Math.min(original.length-1,selected));
            rows.setRowSelectionInterval(selected,selected);
            rows.scrollRectToVisible(rows.getCellRect(selected,0,true));
            boolean review=java.util.Arrays.stream(details).anyMatch(s->s.contains("재정의"));
            status.setText(error?"문법 확인이 필요해요":review?"이름이 겹쳐요. 복사 후 도구 이름을 확인하세요.":
                result.header.isEmpty()?"현재 파일  ·  "+original.length+"줄":"복사할 때 추가  ·  "+result.header.replace("\n",", "));
            fullCode=error?"":(result.header.isEmpty()?"":result.header+"\n\n")+String.join("\n",result.code);
            copy.setEnabled(!error&&!source.isBlank());
        }
    }
}
