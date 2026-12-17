package dev.naratmal;

import javax.swing.SwingUtilities;
import java.nio.file.*;
import java.util.List;

public class AutoTestCheck {
    static String python;
    static List<CheckAnswers.Row> run(String goal,String source)throws Exception{
        var cmd=new ProcessBuilder(python,"-I","-B","-X","utf8","-c",
            "import runpy,sys,os;sys.path.insert(0,os.getcwd());runpy.run_module('naratmal.autotest',run_name='__main__')");
        return CheckAnswers.review(cmd,goal,source);
    }
    static void require(boolean ok,Object reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        python=args[0];
        Path out=Path.of(args[1]);
        for(String name:List.of("member","pass","stock","attendance","fee","custom")){
            String src=Files.readString(out.resolve(name+".han"));
            var rows=run(HintDeck.seed(null,src),src);
            String split=Files.readString(out.resolve(name+"-split.han"));
            var functionRows=run(HintDeck.seed(null,split),split);
            require(rows.stream().map(CheckAnswers.Row::status).toList().equals(
                functionRows.stream().map(CheckAnswers.Row::status).toList()),functionRows);
            System.out.println(name+" cases: "+rows.size());
            if(name.equals("custom")){
                require(rows.stream().anyMatch(r->r.status().equals("실패")&&r.note().contains("시간=0")&&r.note().contains("0으로")),rows);
                String safe="거리 = 10\n시간 = 2\n만약 시간 > 0:\n    출력(거리 / 시간)\n아니면:\n    출력('시간을 확인하세요')";
                rows=run(HintDeck.seed(null,src),safe);
                require(rows.stream().anyMatch(r->r.status().equals("직접 확인")&&r.note().contains("시간을 확인하세요")),rows);
            }
            require(rows.size()>=3&&rows.stream().anyMatch(r->r.status().equals("통과"))
                &&rows.stream().noneMatch(r->r.status().equals("실패")),rows.get(0).note());
        }
        String src=Files.readString(out.resolve("member.han"));
        String goal=HintDeck.seed(null,src);
        var broken=run(goal,src.replace(">= 30000","> 30000"));
        require(broken.stream().anyMatch(r->r.status().equals("실패")&&r.note().contains("주문금액=30000")&&r.note().contains("33000")),broken);
        var pending=run(goal,Scaffold.generate(goal));
        require(pending.stream().anyMatch(r->r.status().equals("빈칸")),pending);
        var direct=run("점수를 입력받아 60점 이상이면 합격을 표시하고 아니면 불합격을 표시한다.",
            "점수 = 정수(입력())\n만약 점수 > 60:\n    출력('합격')\n아니면:\n    출력('불합격')");
        require(direct.stream().anyMatch(r->r.status().equals("실패")&&r.note().contains("점수=60")),direct);
        SwingUtilities.invokeAndWait(()->{
            var p=new CheckAnswers.Panel();
            p.display(broken);
            require(p.rows.getSelectedValue().status().equals("실패")&&p.go.isEnabled(),p.summary.getText());
            require(p.detail.getText().contains("예상 결과")&&p.detail.getText().contains("계산 결과"),p.detail.getText());
        });
        System.out.println("Auto test generation and UI passed");
    }
}
