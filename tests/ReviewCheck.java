package dev.naratmal;

import javax.swing.SwingUtilities;
import java.nio.file.*;
import java.util.List;

public class ReviewCheck {
    static String python;
    static List<CheckAnswers.Row> compare(String goal,String source)throws Exception{
        var cmd=new ProcessBuilder(python,"-I","-B","-X","utf8","-c",
            "import runpy,sys,os;sys.path.insert(0,os.getcwd());runpy.run_module('naratmal.review',run_name='__main__')");
        return CheckAnswers.review(cmd,goal,source);
    }
    static void require(boolean ok,Object reason){if(!ok)throw new AssertionError(reason);}
    static void has(List<CheckAnswers.Row> rows,String title,String status){
        require(rows.stream().anyMatch(r->r.status().equals(status)&&r.note().startsWith(title)),rows);
    }
    public static void main(String[] args)throws Exception{
        python=args[0];
        Path out=Path.of(args[1]);
        String member=Files.readString(out.resolve("member.han"));
        String goal=HintDeck.seed(null,member);
        var good=compare(goal,member);
        var split=Files.readString(out.resolve("member-split.han"));
        var splitRows=compare(goal,split);
        require(splitRows.size()==good.size()&&splitRows.stream().allMatch(r->r.status().equals("찾음")),splitRows);
        var disconnected=compare(goal,split.replace("배송비 = 배송비정하기(할인후금액)","배송비 = 배송비정하기(주문금액)"));
        has(disconnected,"함수 연결","직접 확인");
        System.out.println(good);
        require(good.stream().allMatch(r->r.status().equals("찾음")),good);
        var broken=compare(goal,member.replace(">= 30000","> 30000").replace("* 10 /","* 5 /")
            .replace("출력(최종결제금액)","# 출력(최종결제금액)"));
        has(broken,"조건 · 할인후금액","다름");
        has(broken,"처리 · 할인액","다름");
        has(broken,"출력 · 결과 표시","빠짐");
        var swapped=compare(goal,member.replace("배송비 = 0","배송비 = 123").replace("배송비 = 3000","배송비 = 0").replace("배송비 = 123","배송비 = 3000"));
        has(swapped,"조건 · 배송비 분기","다름");
        String handwritten="점수 = 60\n만약 점수 > 60:\n    출력('합격')\n";
        var small=compare("점수를 입력받아 60점 이상이면 합격을 표시하고 아니면 불합격을 표시한다.",handwritten);
        System.out.println(small);
        has(small,"조건 · 점수","다름");
        has(small,"조건 · 반대 경우","빠짐");
        var stock=compare(HintDeck.seed(null,Files.readString(out.resolve("stock.han"))),Files.readString(out.resolve("stock.han")));
        has(stock,"조건 · 재고와 주문 수량","찾음");
        has(stock,"처리 · 재고 차감","찾음");
        String attendance=Files.readString(out.resolve("attendance.han"));
        has(compare(HintDeck.seed(null,attendance),attendance.replace(" 그리고 출석률"," 또는 출석률")),"조건 · 그리고","다름");
        has(compare(goal,member.replace("최종결제금액 = 할인후금액 + 배송비","최종결제금액 = 할인후금액")),"처리 · 최종결제금액","다름");
        has(compare(goal,Scaffold.generate(goal)),"입력 · 주문금액","빈칸");
        has(compare(goal,"만약 참\n    출력(1)"),"문법","문법");
        SwingUtilities.invokeAndWait(()->{
            var p=new CheckAnswers.Panel();
            p.display(broken);
            require(p.summary.getText().contains("빠짐")&&p.summary.getText().contains("다름"),p.summary.getText());
            p.rows.setSelectedValue(broken.stream().filter(r->r.status().equals("빠짐")).findFirst().orElseThrow(),true);
            require(!p.go.isEnabled(),"missing line should not navigate");
            p.rows.setSelectedValue(broken.stream().filter(r->r.status().equals("다름")).findFirst().orElseThrow(),true);
            require(p.go.isEnabled()&&p.detail.getText().contains("작성한 코드"),p.detail.getText());
        });
        System.out.println("Scenario review protocol and UI passed");
    }
}
