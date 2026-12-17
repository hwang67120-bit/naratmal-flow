package dev.naratmal;
import javax.swing.SwingUtilities;

public class HintCheck {
    private static void questions(){
        String goal="주문금액을 입력받아 회원이면 할인한다. 3만원 이상이면 무료 배송한다. 최종 결제 금액을 출력한다.";
        var p=new Scenario.Panel(goal);
        check(p.fields.size()==3,p.guide.getText());
        var discount=p.fields.get(PlanQuestion.DISCOUNT);
        discount.setText("110%");
        check(p.guide.getText().contains("[확인] 할인율")&&p.status.getText().contains("반영되지"),"invalid");
        discount.setText("12.5%");
        check(p.guide.getText().contains("주문금액 * 12.5 / 100")&&p.guide.getText().contains("[확인] 무료 배송"),"partial");
        p.fields.get(PlanQuestion.FEE).setText("3천 원");
        p.fields.get(PlanQuestion.BASIS).setText("할인 후");
        String guide=p.guide.getText();
        check(!guide.contains("[확인]")&&guide.contains("할인후금액 >= 30000")&&guide.contains("배송비 = 3000"),guide);
        check(guide.indexOf("할인후금액 =")<guide.indexOf("할인후금액 >=")&&guide.indexOf("배송비 = 3000")<guide.indexOf("최종결제금액 ="),guide);
        p.fields.get(PlanQuestion.BASIS).setText("할인 전");
        check(p.guide.getText().contains("할인전금액 >= 30000")&&!p.guide.getText().contains("할인후금액"),"switch basis");
        p.fields.get(PlanQuestion.BASIS).setText("할인 후");
        String saved=Scenario.comments(p.source());
        check(saved.lines().allMatch(line->line.isBlank()||line.startsWith("#")),"comments only");
        String restored=HintDeck.seed(null,saved);
        var reopened=new Scenario.Panel(restored);
        check(guide.equals(reopened.guide.getText()),reopened.guide.getText());
        var deck=new HintDeck(restored);
        deck.choose(1);deck.more();check(deck.text().contains("배송비 = 3000"),"hint reuse");
        discount.setText("2,000원");
        check(!p.guide.getText().contains("12.5")&&p.guide.getText().contains("할인액 = 2000"),"edit");
        discount.setText("");
        check(p.guide.getText().contains("[확인] 할인율")&&!p.guide.getText().contains("2000"),"clear");
        p.input.setText("점수를 입력받아 합격 여부를 표시한다.");
        check(p.fields.size()==1&&!p.source().contains("배송"),"new goal");
        var score=p.fields.get(PlanQuestion.PASS);
        score.setText("60점");
        check(p.guide.getText().contains("[확인] 합격"),"need operator");
        score.setText("60점 이상");
        check(p.guide.getText().contains("점수 >= 60")&&p.guide.getText().contains("60점이면 합격"),p.guide.getText());
        score.setText("60점 초과");
        check(p.guide.getText().contains("점수 > 60")&&p.guide.getText().contains("60점이면 불합격"),"exclusive");
        p.input.setText("주문금액을 입력받는다. 배송비를 더한다. 최종 결제 금액을 출력한다.");
        p.fields.get(PlanQuestion.METHOD).setText("직접 입력");
        check(Plan.analyze(p.source()).input().contains("배송비"),p.guide.getText());
        p.input.setText("주문금액을 입력받아 쿠폰과 포인트를 적용하고 최종 결제 금액을 출력한다.");
        p.fields.get(PlanQuestion.PAYMENT).setText("쿠폰부터 차감");
        check(p.guide.getText().contains("계산 순서 — 쿠폰부터 차감"),p.guide.getText());
        p.input.setText("재고와 주문 수량을 입력받아 재고가 없어도 무조건 차감한다.");
        p.fields.get(PlanQuestion.STOCK).setText("부족분 표시");
        check(p.guide.getText().contains("부족분 표시"),p.guide.getText());
        System.out.println("All seven scenario prompts passed");
    }
    private static void check(boolean ok,String test){if(!ok)throw new AssertionError(test);}
    public static void main(String[] args) throws Exception {
        String goal="주문금액을 입력받아 3만 원 이상이면 무료 배송한다";
        check(HintDeck.seed(null,Scenario.comments(goal)).equals(goal),"goal reuse");
        check(HintDeck.seed("# 재고가 5개 미만이면 알림을 표시한다",Scenario.comments(goal)).startsWith("재고"),"selection overrides goal");
        check(HintDeck.seed(null,"출력(123)").isEmpty(),"do not scan code as prompt");
        var deck=new HintDeck(goal);
        for(int stage=0;stage<4;stage++){
            deck.choose(stage);
            check(!deck.text().contains("___")&&deck.level()==0,"question first");
            deck.more();check(deck.level()==1&&!deck.text().contains("___"),"direction");
            deck.more();deck.more();check(deck.level()==2&&deck.text().contains("___"),"blank");
        }
        deck.choose(1);
        check(deck.text().contains("주문금액 ___ 30000"),"comparison");
        deck.choose(3);
        check(deck.text().contains("29999")&&deck.text().contains("30001"),"boundary");
        deck.reset();
        deck.choose(1);deck.less();check(deck.level()==0,"reset");
        var avg=new HintDeck("국어와 영어 점수를 입력받아 평균이 60점 이상이면 합격");
        avg.choose(1);avg.more();avg.more();
        check(avg.text().contains("길이(값들) > 0")&&avg.text().contains("만약 평균 ___ 60"),"average guard");
        var labels=new HintDeck("입력: 시간, 거리\n처리: 시간으로 거리를 나누기\n출력: 속도");
        labels.choose(1);labels.more();check(labels.text().equals("시간으로 거리를 나누기"),"custom rule");
        var stock=new HintDeck("재고가 5개 미만이면 알림을 보낸다");
        stock.choose(3);stock.more();stock.more();check(stock.text().contains("거짓"),"exclusive");
        SwingUtilities.invokeAndWait(()->{
            questions();
            var panel=new Hints.Panel("");
            check(!panel.next.isEnabled(),"blank");
            panel.goal.setText(goal);
            panel.stage.setSelectedIndex(1);
            panel.next.doClick(0);
            check(panel.body.getText().contains("30000"),"first hint");
            panel.stage.setSelectedIndex(2);
            check(!panel.back.isEnabled(),"independent stage");
            panel.stage.setSelectedIndex(1);
            check(panel.back.isEnabled(),"remember");
            panel.next.doClick(0);
            check(!panel.next.isEnabled(),"last hint");
            panel.back.doClick(0);
            check(panel.next.isEnabled(),"back");
            panel.reset.doClick(0);
            check(!panel.back.isEnabled(),"collapse");
            panel.next.doClick(0);
            panel.goal.setText("두 수를 입력받아 합계를 출력한다");
            check(!panel.back.isEnabled()&&!panel.body.getText().contains("30000"),"new scenario");
            panel.goal.setText("가".repeat(1501));
            check(!panel.next.isEnabled(),"limit");
        });
        System.out.println("Hint stages and Swing controls passed");
    }
}
