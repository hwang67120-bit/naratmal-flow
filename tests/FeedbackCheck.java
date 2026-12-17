package dev.naratmal;

import javax.swing.SwingUtilities;
import java.nio.file.*;
import java.util.List;

public class FeedbackCheck {
    static String python;
    static List<CheckAnswers.Row> grade(String source)throws Exception{
        var cmd=new ProcessBuilder(python,"-I","-B","-X","utf8","-c",
            "import runpy,sys,os;sys.path.insert(0,os.getcwd());runpy.run_module('naratmal.grade',run_name='__main__')");
        var result=CheckAnswers.request(cmd,source);
        System.out.println(result);
        return result;
    }
    static void check(boolean ok,Object detail){if(!ok)throw new AssertionError(detail);}
    public static void main(String[] args)throws Exception{
        python=args[0];
        Path out=Path.of(args[1]);
        String order=Files.readString(out.resolve("member.han"));
        String split=Files.readString(out.resolve("member-split.han"));
        var splitRows=grade(split);
        check(splitRows.size()==5&&splitRows.stream().filter(r->r.status().equals("통과")).count()==3,splitRows);
        var wrong=grade(split.replace("주문금액 - 할인액","주문금액 + 할인액"));
        check(wrong.get(3).status().equals("수정")&&split.lines().toList().get(wrong.get(3).line()-1)
            .contains("할인후금액 = 주문금액"),wrong);
        var good=grade(order.replace("할인후금액 + 배송비","배송비 + 주문금액 - 할인액"));
        check(good.size()==5&&good.stream().filter(r->r.status().equals("통과")).count()==3,good);
        var equivalent=grade(order.replace("주문금액 - 할인액","주문금액 * 0.9 만약 회원여부 아니면 주문금액"));
        check(equivalent.get(3).status().equals("통과"),equivalent.get(3).note());
        var missed=grade(order.replace("주문금액 - 할인액","주문금액 * 0.9"));
        check(missed.get(3).note().contains("회원여부=거짓"),missed.get(3).note());
        var bad=grade(order.replace("주문금액 - 할인액","주문금액 + 할인액").replace("회원여부 = 참","회원여부 = 빈칸_2"));
        check(bad.get(1).status().equals("빈칸")&&bad.get(3).status().equals("수정"),bad);
        check(bad.get(3).note().contains("36000")&&bad.get(3).note().contains("44000"),bad.get(3).note());
        String stock=Files.readString(out.resolve("stock.han"));
        var boundary=grade(stock.replace("0 < 주문수량 <= 재고","주문수량 < 재고"));
        check(boundary.get(2).note().contains("재고=5, 주문수량=5"),boundary.get(2).note());
        var exam=grade(Files.readString(out.resolve("pass.han")).replace("길이(점수들)  #","2  #"));
        check(exam.get(1).status().equals("수정"),exam);
        var fresh=grade(Scaffold.generate(HintDeck.seed(null,order)));
        check(fresh.size()==5&&fresh.stream().allMatch(r->r.status().equals("빈칸")),fresh);
        var changed=grade(order.replace("배송비 = 3000","배송비 = 5000"));
        check(changed.size()==1&&changed.get(0).slot()==0,changed);
        SwingUtilities.invokeAndWait(()->{
            var p=new CheckAnswers.Panel();
            p.display(boundary);
            check(p.rows.getSelectedIndex()==2&&p.detail.getText().contains("예상 참"),p.detail.getText());
            p.display(good);
            check(p.summary.getText().contains("통과 3")&&p.go.isEnabled(),p.summary.getText());
        });
        System.out.println("Feedback protocol and UI passed");
    }
}
