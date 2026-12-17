package dev.naratmal;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

/** Stable keys keep a saved answer associated with its own question. */
enum PlanQuestion {
    STOCK("재고","재고가 부족해도 처리할 때 남은 수량을 어떻게 표시할까요?","부족한 수량을 따로 표시"),
    PASS("합격","합격 기준은 몇 점이고 같은 점수도 포함하나요?","60점 이상 또는 60점 초과"),
    DISCOUNT("할인","할인율이나 고정 할인액은 얼마인가요?","10% 또는 2,000원"),
    FEE("유료배송","무료 배송이 아닐 때 배송비는 얼마인가요?","3000원 또는 3천 원"),
    METHOD("배송방법","배송비를 어떻게 정할까요?","직접 입력, 3000원 또는 지역별 규칙"),
    BASIS("배송기준","배송비 기준은 어떤 금액인가요?","할인 전 또는 할인 후"),
    PAYMENT("결제","결제 금액에 무엇을 더하거나 뺄까요?","쿠폰을 먼저 빼고 배송비를 더한다");

    final String key,prompt,example;
    PlanQuestion(String key,String prompt,String example){
        this.key=key;this.prompt=prompt;this.example=example;
    }
    String pending(){return "[확인] "+prompt;}
    private static final Pattern MONEY=Pattern.compile("(\\d{1,12}|\\d{1,3}(?:,\\d{3}){1,3})(천|만)?원?");
    private static final Pattern SCORE=Pattern.compile("(\\d{1,6}(?:\\.\\d{1,3})?)점?(이상|초과|부터|포함|미포함|제외|>=|>)");
    private static String money(String s){
        var m=MONEY.matcher(s);
        if(!m.matches())return "";
        return m.group(1).replace(",","")+switch(Objects.toString(m.group(2),"")){
            case "천"->"000";case "만"->"0000";default->"";
        };
    }
    // Empty means unanswered or incomplete. Never run a user's text as code.
    String rule(String raw){
        String value=Plan.tidy(raw);
        if(value.isEmpty()||value.length()>150||value.matches("미정|모르겠어요|모름|나중에"))return "";
        String s=value.replace(" ","");
        return switch(this){
            case PASS -> {
                var m=SCORE.matcher(s);
                if(!m.matches())yield "";
                boolean inclusive=Set.of("이상","부터","포함",">=").contains(m.group(2));
                yield (inclusive?">= ":"> ")+m.group(1);
            }
            case DISCOUNT -> {
                if(s.matches("\\d{1,3}(?:\\.\\d{1,3})?%")){
                    String n=s.substring(0,s.length()-1);
                    yield new BigDecimal(n).compareTo(BigDecimal.valueOf(100))<=0?"기준금액 * "+n+" / 100":"";
                }
                String amount=money(s);
                yield s.endsWith("원")&&!amount.isEmpty()?amount:"";
            }
            case BASIS -> switch(s){
                case "전","할인전","할인전금액","원래금액"->"할인전금액";
                case "후","할인후","할인후금액","할인된금액"->"할인후금액";
                default->"";
            };
            case FEE -> s.equals("무료")?"0":money(s);
            case METHOD -> {
                if(s.matches("(?:직접)?입력(?:받기|한다|받는다)?"))yield "입력";
                String amount=money(s);
                if(!amount.isEmpty())yield "배송비 = "+amount;
                yield s.matches("[-+\\d.,%]+원?")?"":value;
            }
            default -> value;
        };
    }

    static final String PREFIX="내 답변 — ";
    record Session(String goal,Map<PlanQuestion,String> answers){
        String save(){
            StringBuilder text=new StringBuilder(goal.strip());
            for(var q:values()){
                String a=answers.getOrDefault(q,"");
                if(!q.rule(a).isEmpty())text.append('\n').append(PREFIX).append(q.key).append(" = ").append(Plan.tidy(a));
            }
            return text.toString();
        }
    }
    static Session read(String source){
        var answers=new EnumMap<PlanQuestion,String>(PlanQuestion.class);
        if(!source.contains(PREFIX))return new Session(source,answers);
        List<String> goal=new ArrayList<>();
        for(String line:source.lines().toList()){
            boolean found=false;
            if(line.startsWith(PREFIX))for(var q:values()){
                String start=PREFIX+q.key+" = ";
                if(line.startsWith(start)){
                    answers.put(q,line.substring(start.length()));
                    found=true;break;
                }
            }
            if(!found)goal.add(line);
        }
        return new Session(String.join("\n",goal),answers);
    }
}
