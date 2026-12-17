package dev.naratmal;

import java.nio.file.*;
import java.util.Map;
import javax.swing.SwingUtilities;

public class LessonCheck {
    static void check(boolean ok,Object reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        String source=new PlanQuestion.Session(
            "주문금액을 입력받아 회원이면 할인한다.\n3만원 이상이면 무료 배송한다. 최종 결제 금액을 출력한다.",
            Map.of(PlanQuestion.DISCOUNT,"10%",PlanQuestion.FEE,"3000원",PlanQuestion.BASIS,"할인 후")).save();
        Lesson first=Lesson.begin(source);
        String flat=first.starter();
        check(flat.contains("# 4. 검증")&&flat.contains("빈칸_1"),flat);
        var second=first.mark(true).choose(1);
        String split=second.starter();
        check(split.contains("함수 할인액구하기")&&split.contains("배송비 = 3000")&&
            !split.contains("할인 기준 금액을 넣으세요.")&&!split.contains("# 4. 검증"),split);
        check(Scaffold.gaps(flat).size()==Scaffold.gaps(split).size(),split);
        check(HintDeck.seed(null,split).equals(source),HintDeck.seed(null,split));
        String third=second.choose(2).starter();
        check(!third.contains("빈칸_")&&!third.contains("반환 ")&&!third.contains("만약 "),third);
        check(HintDeck.seed(null,third).equals(source),third);
        var independent=second.mark(true).choose(3).bind("file:///practice.han");
        check(independent.starter().isEmpty(),independent);
        check(independent.goalFor("file:///practice.han","출력(1)").equals(source),"independent goal");
        check(independent.goalFor("file:///other.han","").isEmpty(),"leaked goal");
        check(independent.goalFor("file:///practice.han","# 내 목표 — 새로운 기능").equals("새로운 기능"),"override");
        var saved=Lesson.restore(independent.serialize());
        check(saved.equals(independent)&&saved.completed()==3&&saved.level()==3,"restore");
        check(saved.change(source).equals(saved),"same goal");
        check(saved.change(source.replace("10%","20%")).completed()==0,"new answers");
        check(Lesson.restore("7\n0\nx\ngoal").equals(Lesson.begin("")),"invalid state");
        SwingUtilities.invokeAndWait(()->{
            var p=new Learning.Panel(first);
            check(!p.back.isEnabled()&&p.next.isEnabled()&&p.preview.getText().equals(flat),"start");
            for(int i=0;i<4;i++){
                check(p.levels.getSelectedIndex()==i,"index");
                p.done.doClick(0);
                if(i<3)p.next.doClick(0);
            }
            check(!p.next.isEnabled()&&p.progress.getText().contains("완주"),"complete");
            p.back.doClick(0);
            check(p.done.isSelected()&&p.preview.getText().equals(third),"back");
            p.done.doClick(0);
            check(p.progress.getText().contains("3 / 4"),"undo");
            var empty=new Learning.Panel(Lesson.begin(""));
            check(!empty.done.isEnabled()&&!empty.hint.isEnabled(),"blank");
        });
        String filled=ScaffoldCheck.fill(split,"32000","참","주문금액","주문금액 - 할인액","할인후금액 + 배송비");
        Files.writeString(Path.of(args[0],"lesson.han"),filled);
        FeedbackCheck.python=args[1];
        var grading=FeedbackCheck.grade(filled);
        check(grading.stream().filter(r->r.status().equals("통과")).count()==3,grading);
        AutoTestCheck.python=args[1];
        var tests=AutoTestCheck.run(source,filled);
        check(tests.size()==12&&tests.stream().allMatch(r->r.status().equals("통과")),tests);
        String ownCode="주문금액 = 50000\n회원여부 = 거짓\n할인후금액 = 주문금액\n만약 회원여부:\n"+
            "    할인후금액 = 주문금액 * 0.9\n배송비 = 3000\n만약 할인후금액 >= 30000:\n"+
            "    배송비 = 0\n출력(할인후금액 + 배송비)";
        var alone=AutoTestCheck.run(saved.goalFor("file:///practice.han",ownCode),ownCode);
        check(alone.size()==12&&alone.stream().allMatch(r->r.status().equals("통과")),alone);
        var wrong=AutoTestCheck.run(saved.goalFor("file:///practice.han",ownCode),ownCode.replace(">=",">"));
        check(wrong.stream().anyMatch(r->r.status().equals("실패")),wrong);
        System.out.println("Four levels, saved progress and assessment checks passed");
    }
}
