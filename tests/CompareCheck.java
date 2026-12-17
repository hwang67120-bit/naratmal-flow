package dev.naratmal;

import javax.swing.SwingUtilities;

public class CompareCheck {
    static Compare.Result request(String python,String source)throws Exception{
        // Load working sources without installing the development library.
        return Compare.request(new ProcessBuilder(python,"-I","-B","-X","utf8","-c",
            "import sys,runpy,os;sys.path.insert(0,os.getcwd());runpy.run_module('naratmal.compare',run_name='__main__')"),source);
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String source="# 주석\n만약 참:\n    출력('🐣', 제곱근(4))\n";
        String bad="값 = 3\n만약 참\n    출력(값)";
        var a=request(args[0],source);
        var b=request(args[0],bad);
        var c=request(args[0],"");
        SwingUtilities.invokeAndWait(()->{
            var ui=new Compare.Panel();
            ui.display(source,a,2);
            check(ui.rows.getRowCount()==4 && ui.rows.getSelectedRow()==2);
            check(ui.note.getText().contains("출력 → print"));
            check(ui.code().equals("import math\n\n# 주석\nif True:\n    print('🐣', math.sqrt(4))\n"));
            check(!ui.rows.isCellEditable(1,1) && ui.copy.isEnabled());
            ui.rows.setRowSelectionInterval(1,1);
            check(ui.note.getText().contains("만약 → if"));
            ui.display(bad,b,0);
            check(ui.rows.getSelectedRow()==1 && !ui.copy.isEnabled() && ui.code().isEmpty());
            check(ui.note.getText().contains("콜론"));
            ui.display("",c,0);
            check(!ui.copy.isEnabled() && ui.rows.getRowCount()==1);
        });
        System.out.println("Comparison protocol and panel passed");
    }
}

