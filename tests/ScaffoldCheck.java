package dev.naratmal;

import java.nio.file.*;
import javax.swing.SwingUtilities;
import static dev.naratmal.PlanQuestion.*;

public class ScaffoldCheck {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static final java.util.Map<String,String> splitCases=new java.util.HashMap<>();
    static String complete(String text,String... values){
        String flat=fill(text,values);
        splitCases.put(flat,splitAndFill(text,values));
        return flat;
    }
    static String fill(String text,String... values){
        var gaps=Scaffold.gaps(text);
        check(gaps.size()==values.length,"Unexpected slots "+gaps.size()+"\n"+text);
        var result=new StringBuilder(text);
        for(int i=gaps.size()-1;i>=0;i--){
            var g=gaps.get(i);
            check(text.substring(g.start(),g.end()).equals("빈칸_"+(i+1)),text);
            result.replace(g.start(),g.end(),values[i]);
        }
        String filled=result.toString();
        check(Scaffold.gaps(filled).isEmpty(),filled);
        var problems=SyntaxCheck.inspect(filled,()->{});
        check(problems.isEmpty(),problems+"\n"+filled);
        return filled;
    }
    static String splitAndFill(String text,String... values){
        String goal=HintDeck.seed(null,text);
        String split=Scaffold.functions(goal);
        check(split.contains("함수 ")&&split.contains("반환 ")&&split.contains("# 실행 순서"),split);
        check(goal.equals(HintDeck.seed(null,split)),"function goal");
        check(Scaffold.gaps(text).size()==Scaffold.gaps(split).size(),split);
        return fill(split,values);
    }
    static String order,exam;
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var p=new Scenario.Panel("주문금액을 입력받아 회원이면 할인한다. 3만원 이상이면 무료 배송한다. 최종 결제 금액을 출력한다.");
            p.tabs.setSelectedIndex(1);
            check(p.preview.getText().contains("[확인]"),"unanswered prompt");
            p.fields.get(DISCOUNT).setText("10%");
            p.fields.get(BASIS).setText("할인 후");
            p.fields.get(FEE).setText("3천 원");
            order=p.preview.getText();
            p.tabs.setSelectedIndex(2);
            check(p.functions.getText().contains("함수 배송비정하기(할인후금액):"),p.functions.getText());
            check(p.functions.getText().contains("최종결제금액 = 결제금액구하기(할인후금액, 배송비)"),p.functions.getText());
            p.tabs.setSelectedIndex(1);
            check(order.contains("할인후금액 >= 30000")&&order.contains("배송비 = 3000")&&order.contains("* 10 / 100"),order);
            check(Scaffold.generate(HintDeck.seed(null,order)).equals(order),"round trip");
            p.fields.get(BASIS).setText("할인 전");
            check(p.preview.getText().contains("주문금액 >= 30000"),p.preview.getText());
            p.input.setText("학생별 점수 목록을 입력받아 평균으로 합격 여부를 출력한다.");
            p.fields.get(PASS).setText("60점 이상");
            exam=p.preview.getText();
            check(exam.contains("만약 평균 >= 60:"),exam);
        });
        String attendance=Scaffold.generate("학생별 점수 목록과 출석률을 입력받아 평균을 구하고 평균이 60점 이상이고 출석률이 80% 이상이면 합격을 표시하고 아니면 재시험을 표시한다.");
        check(attendance.contains("만약 평균 >= 60 그리고 출석률 >= 80:"),attendance);
        String payment=Scaffold.generate(new PlanQuestion.Session("주문금액을 입력받아 쿠폰과 포인트를 적용하고 최종 결제 금액을 출력한다.",java.util.Map.of(PAYMENT,"쿠폰을 빼고 포인트 차감")).save());
        String fee=Scaffold.generate(new PlanQuestion.Session("주문금액을 입력받는다. 배송비를 더한다. 최종 결제 금액을 출력한다.",java.util.Map.of(METHOD,"직접 입력")).save());
        String inventory=Scaffold.generate(new PlanQuestion.Session("재고와 주문 수량을 입력받아 재고가 없어도 무조건 차감한다.",java.util.Map.of(STOCK,"부족분 표시")).save());
        check(inventory.contains("# 부족분 표시"),inventory);
        check(payment.contains("# 쿠폰을 빼고 포인트 차감"),payment);
        var cases=java.util.Map.of(
            "attendance",complete(attendance,"[80, 90]","79","합계(점수들) / 길이(점수들)","\"합격\"","\"재시험\"","\"기록 없음\""),
            "coupon",complete(payment,"20000","1000","500","주문금액 - 쿠폰금액 - 사용포인트"),
            "fee",complete(fee,"15000","2500","주문금액 + 배송비"),
            "shortage",complete(inventory,"3","5","주문수량 <= 재고","재고 - 주문수량","주문수량 - 재고"),
            "member",complete(order,"32000","참","주문금액","주문금액 - 할인액","할인후금액 + 배송비"),
            "guest",complete(order,"30000","거짓","주문금액","주문금액 - 할인액","할인후금액 + 배송비"),
            "pass",complete(exam,"[50, 70]","합계(점수들) / 길이(점수들)","\"합격\"","\"불합격\"","\"점수 없음\""),
            "empty",complete(exam,"[]","합계(점수들) / 길이(점수들)","\"합격\"","\"불합격\"","\"점수 없음\""),
            "stock",complete(Scaffold.generate("재고와 주문 수량을 입력받아 남은 재고를 출력한다."),"5","2","0 < 주문수량 <= 재고","재고 - 주문수량","\"부족\""),
            "custom",complete(Scaffold.generate("입력: 거리, 시간\n처리: 거리 나누기 시간\n출력: 속력"),"10","2","입력값1 / 입력값2","단계1"));
        check(Scaffold.gaps("빈칸_1 = 5").isEmpty(),"ordinary file");
        var basket=complete(Scaffold.generate("여러 상품의 단가와 수량을 입력받아 최종 결제 금액을 출력한다."),
            "[(1000, 2), (3000, 3)]","단가 * 수량","주문금액");
        var manual=complete(Scaffold.generate("입력: 거리, 시간\n처리: 거리 나누기 시간\n처리: 속력에 2를 곱하기\n출력: 두 배 속력"),
            "100","2","입력값1 / 입력값2","단계1 * 2","단계2");
        check(splitCases.get(manual).contains("단계2처리하기(입력값1, 입력값2, 단계1)"),splitCases.get(manual));
        if(args.length>0){
            Files.writeString(Path.of(args[0],"basket-split.han"),splitCases.get(basket));
            Files.writeString(Path.of(args[0],"manual-split.han"),splitCases.get(manual));
        }
        check(Scaffold.gaps(Scaffold.HEADER+"\n# 빈칸_1\n출력(\"빈칸_2\")").isEmpty(),"comment and literal");
        if(args.length>0)for(var entry:cases.entrySet()){
            Files.writeString(Path.of(args[0],entry.getKey()+".han"),entry.getValue());
            Files.writeString(Path.of(args[0],entry.getKey()+"-split.han"),splitCases.get(entry.getValue()));
        }
        System.out.println("Scaffold checks passed");
    }
}
