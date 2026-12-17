package dev.naratmal;
public class PlanCheck {
    static void check(String text,String... words){
        String plan=Plan.describe(text);
        System.out.println(plan.replace("\n"," "));
        for(String word:words)if(!plan.contains(word))throw new AssertionError(word);
        for(String line:Scenario.comments(text).lines().toList())if(!line.isBlank()&&!line.startsWith("#"))throw new AssertionError(line);
    }
    private static Plan.Analysis ordered(String text,String... parts){
        var p=Plan.analyze(text);
        int index=0;
        for(String part:parts){
            while(index<p.steps().size()&&!p.steps().get(index).contains(part))index++;
            if(index++>=p.steps().size())throw new AssertionError(part);
        }
        return p;
    }
    private static void has(String data,String... expected){
        for(String item:expected)if(!data.contains(item))throw new AssertionError(item+" in "+data);
    }
    private static void complex(){
        var order=ordered("단가와 수량을 입력받고 회원 등급을 입력받는다. 단가와 수량을 곱해 주문금액을 계산한다. 회원이면 10% 할인한다. 할인 후 금액이 3만 원 미만이면 배송비 3,000원을 더하고 아니면 무료 배송한다. 최종 결제 금액을 출력하고 주문 내역을 저장한다.",
            "단가 * 수량","10 / 100","금액 < 30000","배송비를 0원","최종 결제","주문 내역");
        has(order.input(),"단가","수량","회원 등급");
        has(order.output(),"최종 결제 금액","주문 내역");
        var exam=ordered("학생별 점수 목록과 출석률을 입력받아 평균을 구하고 평균이 60점 이상이고 출석률이 80% 이상이면 합격을 표시하고 아니면 재시험을 표시한다.",
            "한 항목씩","합계 / 개수","평균 >= 60 그리고 출석률 >= 80","재시험");
        has(exam.test(),"빈 목록","60점","80%","하나씩만");
        has(exam.output(),"합격","재시험");
        var grade=ordered("점수를 입력받아 90점 이상이면 A, 80점 이상이면 B, 그 외에는 C를 출력한다.",
            "점수 >= 90","점수 >= 80","C");
        has(grade.output(),"A","B","C");
        var weather=ordered("온도와 습도를 입력받아 온도가 -1.5도 미만이거나 습도가 90% 초과이면 ‘주의, 대피하고 기다리세요!’를 표시한다. 기록을 저장한다.",
            "온도 < -1.5 또는 습도 > 90","기록");
        has(weather.output(),"주의, 대피하고 기다리세요!","저장");
        var manual=ordered("입력: 재고 수량\n입력: 주문 수량\n처리: 재고 확인\n처리: 주문 수량 차감\n출력: 남은 재고","재고 확인","주문 수량 차감");
        has(manual.input(),"재고 수량","주문 수량");
        if(!manual.output().equals("남은 재고"))throw new AssertionError(manual);
        String lines="1. 이름, 점수, 출석률을 입력받는다\n2. 점수가 70점 이상이고 출석률이 80% 이상이면 합격을 표시한다\n3. 아니면 보충 학습을 안내한다";
        var multi=ordered(lines,"점수 >= 70 그리고 출석률 >= 80","보충 학습");
        has(multi.input(),"이름, 점수, 출석률");
        String restored=HintDeck.seed(null,Scenario.comments(lines));
        if(!lines.equals(restored))throw new AssertionError(restored);
        var deck=new HintDeck(restored);
        deck.choose(1);deck.more();has(deck.text(),"점수 >= 70","출석률 >= 80","보충 학습");
        var range=ordered("금액을 입력받고 10,000원 이상이고 30,000원 미만이면 쿠폰을 표시한다. 아니면 다음 기회를 안내한다.",
            "금액 >= 10000 그리고 금액 < 30000","다음 기회");
        has(range.test(),"10000원","30000원");
        String stock="재고와 주문 수량을 입력받고 재고가 부족하면 경고를 표시하고 주문을 중단한다. 그렇지 않으면 재고를 차감하고 주문을 저장한다. 마지막으로 처리 결과를 출력한다.";
        var inventory=ordered(stock,"경고","중단","차감","저장","처리 결과");
        has(inventory.steps().get(1),"재고가 부족하면");
        has(inventory.steps().get(3),"앞 조건에 해당하지 않으면");
        if(inventory.steps().get(4).contains("→"))throw new AssertionError(inventory);
        for(String goal:new String[]{stock,lines,"온도가 -1.5도 미만이거나 습도가 80% 이상이면 ‘주의!’를 출력한다."})
            for(int end=0;end<=goal.length();end++)
                if(Plan.describe(goal.substring(0,end)).isBlank())throw new AssertionError(end);
        System.out.println("Complex plans and multiline hints passed");
    }
    private static void inferred(){
        String goal="상품 단가와 수량을 입력받는다. 회원이면 10% 할인한다. 할인 후 금액이 3만 원 미만이면 배송비 3천 원을 추가하고 아니면 무료 배송한다. 최종 결제 금액을 출력하고 주문 내역을 저장한다.";
        var cart=ordered(goal,"[추론] 상품금액 = 단가 * 수량","할인액을 먼저 0","10 / 100","할인후금액 < 30000","무료 배송","상품금액 - 할인액 + 배송비","최종 결제 금액을 출력","주문 내역");
        has(cart.input(),"[추론] 회원 여부");
        if(cart.steps().toString().contains("[확인]"))throw new AssertionError(cart);
        var deck=new HintDeck(goal);
        deck.choose(1);deck.more();has(deck.text(),"[추론] 상품금액","[추론] 최종결제금액");
        ordered("재고와 주문 수량을 입력받아 남은 재고를 출력한다.","주문수량 <= 재고","재고 - 주문수량","남은 재고를 출력");
        ordered("이동 거리와 걸린 시간을 입력받아 속력을 출력한다.","0 이하","거리 / 시간","속력을 출력");
        ordered("상품 가격과 받은 돈을 입력받아 거스름돈을 보여준다.","적으면","받은돈 - 상품가격","거스름돈을 보여");
        var exam=ordered("학생별 점수 목록을 입력받아 평균으로 합격 여부를 출력한다.","점수합계 / 점수개수","[확인] 합격 기준","합격과 불합격","합격 여부를 출력");
        if(exam.toString().contains("60"))throw new AssertionError(exam);
        ordered("주문금액을 입력받아 회원이면 할인한다. 최종 결제 금액을 출력한다.","[확인] 할인율","주문금액 - 할인액");
        ordered("주문금액을 입력받아 회원이면 10% 할인한다. 3만원 이상이면 무료 배송한다. 최종 결제 금액을 출력한다.",
            "[확인] 무료 배송이 아닐 때","[확인] 배송비 기준","최종결제금액 = 주문금액 - 할인액 + 배송비");
        ordered("여러 상품의 단가와 수량을 입력받아 최종 결제 금액을 출력한다.",
            "단가 * 수량","모두 더해 주문금액","최종결제금액 = 주문금액");
        var deduction=ordered("주문금액을 입력받는다. 할인 없이 최종 결제 금액을 출력한다.","최종결제금액 = 주문금액");
        if(deduction.toString().contains("할인액"))throw new AssertionError(deduction);
        var coupon=ordered("주문금액을 입력받아 쿠폰과 포인트를 적용하고 최종 결제 금액을 출력한다.","[확인] 결제 금액");
        if(coupon.toString().contains("최종결제금액 ="))throw new AssertionError(coupon);
        for(int i=0;i<=goal.length();i++)Plan.describe(goal.substring(0,i));
        for(String goalText:new String[]{"입력: 단가와 수량\n처리: 외부 결제 결과 조회\n출력: 최종 결제 금액",
            "단가와 수량을 입력받아 단가와 수량을 곱해 상품금액을 출력한다.",
            "‘거스름돈을 계산해요’라는 문구를 출력한다.",
            "재고와 주문 수량을 입력받고 재고가 부족하면 중단한다. 아니면 재고를 차감한다."}){
            String plan=Plan.describe(goalText);
            if(plan.contains("[추론]")||plan.contains("[확인]"))throw new AssertionError(plan);
        }
        System.out.println("Inference checks passed");
    }
    public static void main(String[] args){
        inferred();
        complex();
        check("주문금액을 입력받아 3만 원 이상이면 무료 배송하고 아니면 배송비 3000원을 출력한다","주문금액 —",">= 30000","3000원");
        check("국어와 영어 점수를 입력받아 평균을 구하고 60점 이상이면 합격을 표시한다","국어, 영어 점수","평균 >= 60","합격");
        check("재고가 5개 미만이면 알림을 보내고 싶다","재고수량 < 5","거짓");
        check("두 수를 입력받아 합계를 출력한다","두 수 —","첫번째 + 두번째");
        check("입력: 거리, 시간\n처리: 거리를 시간으로 나누기\n출력: 속력","거리, 시간","거리를 시간으로 나누기","속력");
        check("무엇을 만들까","어떤 값","어떤 계산","결과는 무엇");
        check("온도가 30도 초과이면 경고를 표시한다","온도 > 30","경고");
        check("이름을 입력받아 인사말을 출력한다","이름 —","인사말");
    }
}
