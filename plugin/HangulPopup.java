package dev.naratmal;

import com.intellij.codeInsight.AutoPopupController;
import com.intellij.codeInsight.lookup.LookupManager;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.event.*;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.util.Key;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Also handle Korean IME edits that bypass the single-character typing handler. */
public final class HangulPopup implements EditorFactoryListener {
    private static final Key<Watch> WATCH = Key.create("naratmal.hangul.popup");
    @Override public void editorCreated(EditorFactoryEvent event) {
        Editor ed = event.getEditor();
        if (ed.getProject()==null || ed.isViewer()) return;
        var file=FileDocumentManager.getInstance().getFile(ed.getDocument());
        if (file==null || !"han".equalsIgnoreCase(file.getExtension())) return;
        Watch watch=new Watch(ed);
        ed.putUserData(WATCH,watch);
        ed.getDocument().addDocumentListener(watch);
    }
    @Override public void editorReleased(EditorFactoryEvent event) {
        Editor ed=event.getEditor();
        Watch watch=ed.getUserData(WATCH);
        if(watch!=null){
            watch.timer.stop();
            ed.getDocument().removeDocumentListener(watch);
            ed.putUserData(WATCH,null);
        }
    }
    private static final class Watch implements DocumentListener {
        final Editor ed;
        final Timer timer;
        int offset;
        long stamp;
        Watch(Editor ed){
            this.ed=ed;
            timer=new Timer(90,e->show());
            timer.setRepeats(false);
        }
        @Override public void documentChanged(DocumentEvent event) {
            if(!SwingUtilities.isEventDispatchThread()) return;
            timer.stop();
            var added=event.getNewFragment();
            if(added.isEmpty() || added.length()>32 || added.toString().contains("\n"))return;
            char last=added.charAt(added.length()-1);
            if(last<'가'||last>'힣')return;
            offset=event.getOffset()+added.length();
            stamp=event.getDocument().getModificationStamp();
            timer.restart();
        }
        void show(){
            var project=ed.getProject();
            if(ed.isDisposed() || project==null || project.isDisposed()
                || !ed.getContentComponent().isFocusOwner()
                || ed.getCaretModel().getCaretCount()!=1 || ed.getSelectionModel().hasSelection()
                || ed.getCaretModel().getOffset()!=offset || ed.getDocument().getModificationStamp()!=stamp
                || LookupManager.getActiveLookup(ed)!=null) return;
            var file=FileDocumentManager.getInstance().getFile(ed.getDocument());
            if(file==null || file.getFileType()!=Han.FileKind.INSTANCE) return;
            AutoPopupController.getInstance(project).scheduleAutoPopup(ed);
        }
    }
}
