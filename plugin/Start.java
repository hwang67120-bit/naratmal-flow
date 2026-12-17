package dev.naratmal;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.swing.*;

public final class Start extends AnAction {
    static final String TITLE = "나랏말로 기능 만들기";
    static String example(String key, String goal) throws IOException {
        try (InputStream stream = Start.class.getResourceAsStream("/examples/" + key + ".han")) {
            if (stream == null) throw new IOException("예제를 찾을 수 없어요.");
            String body = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                .replace("\r\n", "\n").stripTrailing();
            String comment = goal.isBlank() ? "" : "# 내 목표 — " + goal.replaceAll("\\R", " ").strip() + "\n";
            return comment + "from 나랏말 import 실행, 켜기\n\n실행(r'''\n" + body + "\n''', 흐름=켜기)\n";
        }
    }

    @Override public void actionPerformed(AnActionEvent event) {
        Project project = event.getProject();
        Editor editor = event.getData(CommonDataKeys.EDITOR);
        if (project == null || editor == null) return;
        var doc = editor.getDocument();
        var file = FileDocumentManager.getInstance().getFile(doc);
        if (file == null || !"py".equals(file.getExtension()) || !doc.isWritable()
                || editor.isViewer() || !doc.getText().isBlank()) {
            Messages.showInfoMessage(project, "새로 만든 빈 .py 파일 안에서 실행해 주세요. 기존 코드는 그대로 둡니다.", TITLE);
            return;
        }
        JTextField goal = new JTextField(34);
        JComboBox<String> choice = new JComboBox<>(new String[]{
            "조건 판단   ·   배송비 계산하기", "여러 값 합치기   ·   남은 예산 계산하기", "값 변환   ·   초를 분과 초로 바꾸기"});
        Object[] fields = {"어떤 기능을 만들고 싶나요? (선택)", goal,
            "가장 비슷한 예제를 고르세요.", choice,
            "목표는 주석으로 남아요. 예제의 입력과 규칙을 바꿔 보세요."};
        if (JOptionPane.showConfirmDialog(editor.getComponent(), fields, TITLE,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            String key = new String[]{"조건","합산","변환"}[choice.getSelectedIndex()];
            String src = example(key, goal.getText());
            if (project.isDisposed() || editor.isDisposed()) return;
            WriteCommandAction.runWriteCommandAction(project, TITLE, null, () -> {
                if (doc.isWritable() && doc.getText().isBlank()) {
                    doc.setText(src);
                    editor.getCaretModel().moveToOffset(src.indexOf("# ①"));
                }
            });
        } catch (IOException ex) {
            Messages.showErrorDialog(project, ex.getMessage(), TITLE);
        }
    }
}
