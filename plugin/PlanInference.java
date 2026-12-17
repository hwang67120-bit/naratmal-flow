package dev.naratmal;

import java.util.*;
import java.util.regex.Pattern;
import static dev.naratmal.PlanQuestion.*;

/** Suggest prerequisites before their first use. Never pick a missing business threshold. */
final class PlanInference {
    private static final String FINAL="(?:(?:최종)?(?:결제금액|결제액|결제할금액)|총결제금액|최종금액|지불할금액)";
    private static final String AMOUNT="주문금액|상품금액|총액|합계|총금액";
    private static final String SALE="할인(?!하지않|안|없|없이|제외|하지말|을하지않|은없)";
    private static final String READ="(?:을|를)?(?:입력|받아|받고|불러|읽어)";
    private static final String WRITE="출력|표시|보여|알려|반환|저장|안내";
    private final String text;
    private final boolean checkout,product,discount,shipping,stock,change,speed,average,pass,active;
    private final String quantity;
    private boolean subtotalDone,discountDone,shippingDone,finalDone,stockDone,changeDone,speedDone,averageDone,passDone;
    private final Set<String> missing=new LinkedHashSet<>();

    private final Map<PlanQuestion,String> answers;
    String basis="";
    private String discountRule="",fee="";
    private boolean readFee;
    private String ask(PlanQuestion q,List<String> steps){
        String rule=q.rule(answers.getOrDefault(q,""));
        if(rule.isEmpty())steps.add(q.pending());
        return rule;
    }
    PlanInference(String masked,boolean enabled,Map<PlanQuestion,String> answers){
        this.answers=answers;
        text=enabled?compact(masked):"";
        checkout=has(text,FINAL)&&!has(text,FINAL+READ)&&has(text,AMOUNT+"|단가|수량|가격|할인|배송비|배송료|무료배송");
        product=has(text,"단가|상품가격|가격")&&text.contains("수량")&&
            (checkout||has(text,AMOUNT+"|판매금액"));
        discount=checkout&&has(text,SALE)&&!has(text,"할인(?:을|은)?(?:하지않|안|없|없이|제외|하지말)");
        shipping=checkout&&has(text,"배송비|배송료|무료배송")&&!has(text,"배송비(?:를|는)?(?:제외|빼고|포함하지않)");
        var qty=Pattern.compile("(?:주문|구매|판매|출고|요청)수량").matcher(text);
        quantity=qty.find()?qty.group():"";
        stock=text.contains("재고")&&!quantity.isEmpty()&&
            has(text,"차감|줄이|줄인|빼|남은재고|남는재고|출고한다");
        change=text.contains("거스름돈")&&!has(text,"거스름돈"+READ+"|거스름돈(?:을|은)?(?:계산하지않|없|주지않)");
        speed=has(text,"속력|평균속도")&&text.contains("거리")&&text.contains("시간");
        pass=text.contains("합격")&&!has(text,"합격(?:자|률|증)")&&has(text,"점수|성적|평균");
        average=!speed&&text.contains("평균")&&has(text,"점수|성적|목록|국어|영어|수학")&&
            !has(text,"평균(?:점수)?"+READ);
        active=checkout||product||stock||change||speed||
            (average&&(!pass||!has(text,"\\d+점?(?:이상|이하|초과|미만)")||has(text,"출석|목록|학생별")))||
            (pass&&!has(text,"\\d+(?:점|%)?(?:이상|이하|초과|미만|넘으면)|기준|컷"));
    }
    private static String compact(String s){return s.replaceAll("\\s+","");}
    private static boolean has(String s,String pattern){return Pattern.compile(pattern).matcher(s).find();}
    boolean active(){return active;}
    void addInputs(Set<String> inputs){
        String known=compact(String.join(",",inputs));
        for(String item:missing)if(!known.contains(compact(item)))inputs.add("[추론] "+item);
    }
    void before(String raw,List<String> steps,Set<String> tests){
        basis=discountRule=fee="";
        readFee=false;
        if(!active())return;
        String s=compact(raw);
        if(has(s,READ)&&!has(s,WRITE))return;
        if(product||checkout)order(s,steps,tests);
        if(stock&&!stockDone&&has(s,"재고|출고|차감")){
            if(has(s,"부족|충분|가능|비교|검사|확인|보다|초과|이하|이상|미만|[<>]"))stockDone=true;
            else if(has(s,"차감|줄이|줄인|빼|남은재고|남는재고|출고한다")){
                stockDone=true;
                String qty=quantity;
                if(has(text,"음수허용|마이너스재고|재고가없어도|부족해도|무조건")){
                    String rule=ask(STOCK,steps);
                    if(!rule.isEmpty()){
                        steps.add("[답변] 재고가 부족하면 다음 규칙을 적용하세요. "+rule);
                        tests.add("재고가 한 개 부족할 때 확인할 내용 — "+rule);
                    }
                }
                else steps.add("[추론] 차감 전에 "+qty+" > 0 그리고 "+qty+" <= 재고인지 확인하세요. 부족할 때의 처리는 따로 정하세요.");
                if(!has(text,"차감|빼|줄이|줄인"))steps.add("[추론] 출고가 가능하면 남은재고 = 재고 - "+qty+"로 계산하세요.");
                tests.add("요청량이 0일 때, 재고와 같을 때, 한 개 초과할 때를 확인하세요.");
            }
        }
        if(change&&!changeDone&&s.contains("거스름돈")){
            changeDone=true;
            if(!has(text,"받은돈|낸돈|지불한금액|현금|받은금액|지불금액"))missing.add("받은 돈");
            if(!has(text,"가격|물건값|상품값|상품금액|결제금액|총액|물품값"))missing.add("상품 가격");
            if(!has(text,"부족|모자|적으면|작으면|충분|[<>]"))
                steps.add("[추론] 받은 돈이 상품 가격보다 적으면 부족한 금액을 안내할지 정하세요.");
            if(!has(text,"빼|뺀|차이|차감|[가-힣0-9]-"))steps.add("[추론] 돈이 충분하면 거스름돈 = 받은돈 - 상품가격으로 계산하세요.");
            tests.add("낸 돈이 가격과 같을 때 거스름돈이 0인지, 적을 때 음수가 표시되지 않는지 확인하세요.");
        }
        if(speed&&!speedDone&&has(s,"속력|평균속도|나누|나눠")){
            speedDone=true;
            if(!has(text,"시간.{0,5}(?:0|영)|0보다|0이아니"))steps.add("[추론] 걸린 시간이 0 이하이면 나누기 전에 다시 입력받을지 정하세요.");
            if(!has(text,"나누|나눠|/"))steps.add("[추론] 거리와 시간의 단위를 맞추고 속력 = 거리 / 시간으로 계산하세요.");
            tests.add("시간이 0일 때와 1시간에 10km를 이동할 때를 시험하세요.");
        }
        if(average&&!averageDone&&has(s,"평균|합격")){
            averageDone=true;
            if(!has(s,"평균(?:점수)?(?:을|를)?(?:계산|구하|구해|구한|내고|낸)")){
                steps.add("[추론] 점수가 하나 이상일 때만 평균 = 점수합계 / 점수개수로 계산하세요.");
                tests.add("점수가 하나도 없으면 평균을 계산하지 않는지 확인하세요.");
            }
        }
        if(pass&&!passDone&&s.contains("합격")){
            passDone=true;
            if(!has(text,"\\d+(?:점|%)?(?:이상|이하|초과|미만|넘으면)|기준|컷|[<>]|이면|라면|(?<!입력)하면|일때")){
                String rule=ask(PASS,steps);
                String value=text.contains("평균")?"평균":"점수";
                if(rule.isEmpty()){
                    steps.add("[추론] "+value+(value.equals("평균")?"을":"를")+" 합격 기준과 비교해 합격과 불합격으로 나누세요.");
                    tests.add("기준 점수 바로 아래, 같은 점수, 바로 위를 시험하세요.");
                }else{
                    steps.add("[답변] 만약 "+value+" "+rule+"이면 합격, 아니면 불합격으로 정하세요.");
                    tests.add(rule.split(" ")[1]+"점이면 "+(rule.startsWith(">=")?"합격":"불합격")+"이에요. 바로 아래와 위도 시험하세요.");
                }
            }
        }
    }

    void after(List<String> steps,Set<String> inputs){
        if(readFee)inputs.add("배송비");
        appendAmounts(steps);
    }
    private void appendAmounts(List<String> steps){
        if(!discountRule.isEmpty()){
            steps.add("[답변] 할인이 적용될 때 할인액 = "+discountRule+"로 계산하세요.");
        }
        if(!fee.isEmpty())steps.add("[답변] 무료 배송 조건이 맞지 않으면 배송비 = "+fee+"로 정하세요.");
        fee=discountRule="";
    }

    private void order(String s,List<String> steps,Set<String> tests){
        boolean pay=checkout&&has(s,FINAL);
        boolean sale=discount&&has(s,SALE);
        boolean ship=shipping&&has(s,"배송비|배송료|무료배송");
        if(product&&!subtotalDone&&has(s,"곱|\\*|"+AMOUNT+"|판매금액|할인|배송|"+FINAL)){
            subtotalDone=true;
            if(!has(s,"곱|\\*")&&!has(text,"(?:주문금액|상품금액)"+READ)){
                steps.add("[추론] 상품금액 = 단가 * 수량으로 먼저 계산하세요.");
                if(has(text,"여러|목록|상품별|각상품|장바구니"))steps.add("[추론] 각 상품금액을 모두 더해 주문금액을 구하세요.");
                tests.add("단가 1,000원에 수량 2개면 상품금액이 2,000원인지 확인하세요.");
            }
        }
        if(sale&&!discountDone){
            discountDone=true;
            if(has(text,"회원이면|회원만|회원에게|회원인경우|회원은|회원할인")&&!has(text,"회원(?:여부|등급|정보)"+READ))missing.add("회원 여부");
            if(!has(text,"\\d+(?:\\.\\d+)?%.{0,5}할인|할인(?:율|률)?(?:은|이)?\\d+(?:\\.\\d+)?%|\\d+(?:천|만)?원(?:을)?할인|할인(?:율|액|금액)"+READ))
                discountRule=ask(DISCOUNT,steps).replace("기준금액",base());
            if(!discountRule.isEmpty())tests.add("할인 대상의 할인액이 다음 식의 결과와 같은지 확인하세요. "+discountRule);
            if(has(s,"회원|이면|하면|이상|초과")&&!has(text,"비회원|할인액.{0,3}0원|아니면.{0,8}할인"))
                steps.add("[추론] 할인이 적용되지 않는 경우를 위해 할인액을 먼저 0으로 두세요.");
        }
        if(ship&&!shippingDone){
            shippingDone=true;
            if(has(text,"무료배송|배송비.{0,6}(?:무료|면제)")&&has(s,"이면|하면|미만|이상|초과|이하|회원만")&&!has(text,"(?:배송비|배송료).{0,6}[1-9][\\d,]*(?:천|만)?원|유료배송비"+READ))
                fee=ask(FEE,steps);
            else if(!has(text,"무료배송|배송비.{0,6}(?:무료|면제)|(?:배송비|배송료).{0,6}\\d+(?:천|만)?원|배송비"+READ)){
                String method=ask(METHOD,steps);
                readFee=method.equals("입력");
                if(!method.isEmpty()){
                    steps.add("[답변] "+(readFee?"배송비를 직접 입력받으세요.":"배송비 규칙 — "+method));
                    tests.add("배송비가 정한 방식대로 반영됐는지 확인하세요. "+method);
                }
            }
            if(!fee.isEmpty())tests.add("무료 배송이면 0원, 아니면 "+fee+"원인지 확인하세요.");
            if(discount&&has(s,"이상|미만|초과|이하")&&!has(s,"할인후|할인전|할인된")){
                basis=ask(BASIS,steps);
                if(!basis.isEmpty()){
                    steps.add("[답변] 배송비를 비교하기 전에 "+basis+" = "+base()+(basis.equals("할인후금액")?" - 할인액":"")+"으로 정하세요.");
                    tests.add("할인 전후로 무료 배송 여부가 달라지는 주문에서 "+basis+" 기준을 확인하세요.");
                }
            }
        }
        if(!pay||finalDone)return;
        finalDone=true;
        appendAmounts(steps);
        if(!product&&!has(text,"(?:주문금액|상품금액|총액|가격|금액)"+READ))missing.add("주문금액");
        if(has(text,"세금|부가세|쿠폰|적립금|포인트|수수료|환불|중복할인|배송비포함|이미할인|할인후금액"+READ)){
            String method=ask(PAYMENT,steps);
            if(!method.isEmpty()){
                steps.add("[답변] 최종 결제 금액 계산 순서 — "+method);
                tests.add("각 항목이 한 번씩만 반영됐는지 답변과 대조하세요. "+method);
            }
        }else if(!has(text,"(?:더하|더해|더한|합치|합산|\\+|=).{0,12}"+FINAL+"|"+FINAL+".{0,15}(?:더하|더해|합산|=)")&&
                !has(text,FINAL+READ)){
            steps.add("[추론] 최종결제금액 = "+base()+(discount?" - 할인액":"")+(shipping?" + 배송비":"")+"로 계산하세요.");
            tests.add("최종 결제 금액에 각 항목이 한 번씩만 반영됐는지 확인하세요.");
        }
    }
    private String base(){
        return product&&!has(text,"여러|목록|상품별|각상품|장바구니")?"상품금액":"주문금액";
    }
}
