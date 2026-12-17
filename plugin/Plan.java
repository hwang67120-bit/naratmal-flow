package dev.naratmal;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

/** Local practice hints. Never evaluate the student's text. */
public final class Plan {
    static final Pattern LIMIT = Pattern.compile(
        "(-?\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*([천만]?)\\s*(원|점|개|살|세|명|도|회|초|분|시간|일|번|%)?\\s*(이상|이하|미만|초과|보다 크|보다 작|넘으면|넘을 때)");
    static Comparison compare(String key,Matcher limit){
        BigDecimal amount=new BigDecimal(limit.group(1).replace(",","")).movePointRight(
            limit.group(2).equals("만")?4:limit.group(2).equals("천")?3:0).stripTrailingZeros();
        String op=switch(limit.group(4)){case "이상"->">=";case "이하"->"<=";case "미만","보다 작"->"<";default->">";};
        return new Comparison(key,op,amount.toPlainString());
    }
    private static final Pattern LABEL = Pattern.compile("(?m)(?:^|[\\s,;])(?:\\d[.)]\\s*)?(입력|처리|출력)\\s*[:：]\\s*");
    private static String match(String text,String pattern) {
        Matcher m=Pattern.compile(pattern).matcher(text);
        return m.find()?m.group(1).strip():"";
    }
    static String tidy(String s){return s.replaceAll("\\s+"," ").strip();}
    private static Map<String,String> fields(String text){
        Matcher m=LABEL.matcher(text);
        Map<String,String> map=new HashMap<>();
        String prev=null; int start=0;
        while(m.find()){
            if(prev!=null) map.merge(prev,tidy(text.substring(start,m.start())),(a,b)->a+"; "+b);
            prev=m.group(1);start=m.end();
        }
        if(prev!=null)map.merge(prev,tidy(text.substring(start)),(a,b)->a+"; "+b);
        return map;
    }
    private static String input(String s){
        String raw=match(s,"(?:^|[.?!]\\s*|사용자가 |사용자로부터 |사용자에게 |사용자에게서 )([^.!?]{1,60}?)(?:을|를)?\\s*(?:입력\\s*받|입력하|입력해|받아|받고|받으)");
        return raw.replaceFirst("^(?:사용자로부터|사용자에게서|사용자에게|사용자가|나는|내가)\\s*","")
                  .replaceAll("(?:과|와|하고|이랑|랑)\\s+",", ").strip();
    }
    private static String variable(String name){
        return name.replaceAll("\\s+","").replaceAll("[^가-힣a-zA-Z0-9_]","");
    }
    private static String reason(String s) {
        return match(s,"(?:^|[ ,])([^.,!?]{1,60}?(?:이면|라면|하면|일 때|할 때|있으면|없으면|같으면|맞으면|되면|부족하면|넘으면|다면))(?=[ ,]|$)");
    }
    private static String output(String s){
        String[] parts=s.split("(?:해서|하여|하고|받아|받고|받으면|이면|라면|하면|구해|계산해|계산한 뒤|다음|면|,|\\.)\\s+");
        for(int i=parts.length-1;i>=0;i--){
            String goal=match(parts[i],"^([^,.!?]{1,35}?)(?:을|를)?\\s*(?:출력|표시|보여|알려|반환|저장|전송)");
            if(!goal.isEmpty())return goal;
        }
        return "";
    }
    record Comparison(String variable,String operator,String amount){}
    record Analysis(String input,List<String> steps,String output,String test,Comparison comparison,boolean detailed){}
    public static String describe(String source){
        String s=tidy(PlanQuestion.read(source).goal());
        if(s.isEmpty())return "만들고 싶은 기능을 한 문장씩 순서대로 적어 보세요.";
        if(s.length()>1500)return "한 번에 한 기능씩 1,500자 이내로 적어 주세요.";
        Analysis plan=analyze(source);
        return format(plan.input(),plan.steps(),plan.output(),plan.test());
    }
    static Analysis analyze(String source){
        var session=PlanQuestion.read(source);
        source=session.goal();
        String s=tidy(source);
        Comparison comparison=null;
        Map<String,String> labels=fields(source);
        Analysis detailed=MultiPlan.parse(source,labels,session.answers());
        if(detailed!=null)return detailed;
        String in=input(s),out=output(s);
        List<String> steps=new ArrayList<>();
        String test="평소 입력과 예외적인 입력을 하나씩 정하고 예상 결과와 비교하세요.";
        boolean ship=s.matches(".*(?:배송비|무료\\s*배송|배송료).*");
        boolean avg=s.contains("평균");
        boolean total=s.matches(".*(?:합계|총합|더하|더해|더한|합산|합을|모두 더).*");
        boolean product=s.matches(".*(?:곱하|곱해|곱한|단가.*수량|가격.*수량|수량.*가격).*");
        boolean left=s.matches(".*(?:잔액|남은 돈|남는 돈|남은 금액|차감).*");
        boolean login=s.contains("로그인")||s.contains("비밀번호");
        boolean stock=s.contains("재고");
        boolean pass=s.contains("합격")||s.contains("통과");
        boolean adult=s.contains("성인") && !s.contains("성인용");
        boolean score=s.contains("점수")||s.contains("성적");
        boolean list=s.matches(".*(?:목록|여러|각각|리스트|내역|매일|학생별|반복|하나씩|마다).*");
        Matcher limit=LIMIT.matcher(s);
        boolean numeric=limit.find();
        String subject=numeric?match(s.substring(0,limit.start()).strip(),"([가-힣A-Za-z_]+?)(?:이|가|은|는)$"):"";
        if(in.isEmpty()){
            if(ship)in="주문금액";
            else if(stock)in="재고 수량";
            else if(login)in="아이디, 비밀번호 (연습용 가상 값)";
            else if(adult)in="나이";
            else if(product)in="단가, 수량";
            else if(left)in="처음 금액, 지출 내역";
            else if(avg||total)in=score?"점수 목록":"계산할 값들의 목록";
            else if(!subject.isEmpty())in=subject;
            else if(score||pass)in="점수";
            else in=match(s,"^([^,。.!?]{1,30}?)(?:을|를)\\s*(?:검색|저장|정렬|등록|추가|삭제|계산|찾|변환|필터|기록)");
        }
        in=labels.getOrDefault("입력",in);
        String name=variable(in);
        if(name.isEmpty()||name.length()>14||in.contains(",")||in.contains("목록"))name="값";
        if(product)steps.add(s.contains("단가")||s.contains("가격")?"한 항목의 금액을 단가 × 수량으로 계산하세요. 코드에서는 *를 써요.":"두 값을 곱하세요.  첫번째 * 두번째");
        if(s.contains("인사"))steps.add("입력한 이름 뒤에 인사말을 붙여요.  결과 = 이름 + \"님, 안녕하세요!\"");
        if(!left&&s.matches(".*(?:빼서|빼고|빼기|차이를).*"))steps.add("어느 값에서 뺄지 정하고 차이를 구하세요.  첫번째 - 두번째");
        if(s.matches(".*(?:나누어|나눠|나누기|나눈).*"))steps.add("나누는 값이 0인지 먼저 검사하고 0이 아닐 때만 / 로 나누세요.");
        if(s.matches(".*(?:할인|적립).*")){
            String rate=match(s,"(\\d+(?:\\.\\d+)?)\\s*%");
            steps.add(rate.isBlank()?"적용할 비율이나 고정 금액을 정하세요.":"적용 금액을 계산하세요.  금액 * "+rate+" / 100");
            if(s.contains("할인"))steps.add("원래 금액에서 할인액을 빼세요.");
        }
        if(avg||total||left){
            if(s.contains("두 수")||s.contains("두 숫자"))steps.add("두 값을 더해 합계를 구하세요.  첫번째 + 두번째");
            else steps.add("목록을 하나씩 더하세요. 누적을 0으로 시작하거나 합계(목록값)를 써요.");
            if(avg){
                steps.add("개수가 0이면 먼저 빈 목록을 처리하세요. 나머지는 합계 / 개수로 평균을 구해요.");
                test="값이 10과 20일 때 평균 15가 나오는지, 빈 목록도 처리하는지 확인하세요.";
            }
            if(left)steps.add("처음 금액에서 지출 합계를 빼고 잔액에 저장하세요.");
        }
        if(login)steps.add("연습용 계정과 두 입력이 모두 일치하는지 '그리고'로 검사하세요. 비밀번호는 출력하지 마세요.");
        if(numeric){
            String unit=Objects.toString(limit.group(3),"");
            String key=avg?"평균":ship?"주문금액":stock?"재고수량":!subject.isEmpty()?subject:name;
            if(key.equals("입력받아")||key.equals("받아"))key=name;
            comparison=compare(key,limit);
            String op=comparison.operator(),amount=comparison.amount();
            int at=0;
            if(avg||total||product)at=steps.size();
            steps.add(at,"기준을 비교하세요.  만약 "+key+" "+op+" "+amount+":");
            String a=amount+unit;
            test=a+" 바로 아래, 정확히 "+a+", 바로 위를 시험하세요. 기준과 같을 때 조건은 "+(op.contains("=")?"참":"거짓")+"이에요.";
            if(limit.find())steps.add("다음 기준도 '아니고만약'으로 검사하고, 겹치는 범위는 순서를 정하세요.");
        }else if(ship||pass||stock||adult){
            steps.add("어떤 값이 기준인가요? 기준값과 같은 경우도 포함할지 정하고 '만약'으로 비교하세요.");
        }else if(!login&&!reason(s).isEmpty() && !reason(s).matches(".*(입력하면|받으면)")){
            steps.add("‘"+reason(s)+"’ 조건이 참인 경우와 거짓인 경우를 나누세요.");
        }
        if(ship){
            String price=match(s,"(?:배송비|배송료)(?:는|를|가)?\\s*([\\d,]+(?:천|만)?\\s*원)");
            if(s.matches(".*(?:무료\\s*배송|배송비.{0,10}(?:무료|면제|0원)).*"))
                steps.add("무료인 경우 배송비를 0원으로 정하세요. "+(price.isEmpty()||price.equals("0원")?"유료일 때는 얼마인가요?":"유료 배송비는 "+price+"인지 확인하세요."));
            else steps.add("각 조건에 적용할 배송비를 정하세요.");
            out="배송비"+(s.contains("결제")?"와 최종 결제 금액":"");
        }else if(pass)out=s.contains("합격")?"합격 여부":"통과 여부";
        else if(adult)out="성인 여부";
        else if(login)out="로그인 성공 또는 실패 안내";
        else if(stock && s.contains("알림"))out="재고 알림";
        else if(left)out="남은 금액";
        else if(avg)out="평균";
        else if(total)out="합계";
        else if(product&&out.isEmpty())out="곱한 결과";
        if(numeric&&!ship){
            String[] branches=s.split("(?:아니면|그렇지 않으면|아닐 경우|그 외에는)\\s*",2);
            String yes=match(branches[0],"(?:이상|이하|미만|초과)\\s*(?:이면|일 때|일 경우|면)\\s*([^,.!?]{1,45})");
            if(!yes.isBlank()){
                steps.add("조건이 맞으면 ‘"+yes.strip()+"’ 부분을 구현하세요.");
                if(branches.length==2)steps.add("아니면 ‘"+branches[1]+"’ 부분을 구현하세요.");
                else steps.add("조건이 맞지 않을 때도 결과가 필요한지 정하세요.");
            }
        }
        if(s.contains("검색")||s.contains("찾아"))steps.add("목록에서 조건에 맞는 항목을 찾고 일치하는 항목이 없을 때도 처리하세요.");
        if(s.contains("정렬"))steps.add("정렬 기준과 방향을 정한 뒤 정렬(목록값)을 적용하세요.");
        if(s.contains("저장")||s.contains("등록")||s.contains("기록"))steps.add("저장할 항목을 정하고 중복과 빈 값을 확인한 뒤 기록하세요.");
        if(list&&!avg&&!total&&!left)steps.add(0,"반복할 대상을 목록에 담고 한 항목씩 다음 규칙을 적용하세요.");
        if(labels.containsKey("처리")){
            steps.clear();steps.add(labels.get("처리"));
            comparison=null;
            test="예시 입력으로 직접 계산한 예상 결과와 실제 결과를 비교하세요.";
        }
        out=labels.getOrDefault("출력",out);
        if(steps.isEmpty())steps.add("입력한 값에 어떤 계산이나 판단이 필요한가요? 한 가지 동작부터 적어 보세요.");
        return new Analysis(in,List.copyOf(steps),out,test,comparison,false);
    }
    private static String format(String in,List<String> steps,String out,String test){
        StringBuilder b=new StringBuilder();
        b.append("1. 입력  ·  먼저 필요한 값 준비하기\n")
         .append(in.isBlank()?"어떤 값을 받아야 할까요? 입력할 값의 이름과 예시를 적어 보세요.":in+" — 먼저 예시 값을 변수에 넣고 확인하세요.").append("\n\n");
        b.append("2. 처리  ·  규칙을 순서대로 구현하기\n");
        for(int i=0;i<steps.size();i++)b.append("  ").append(i+1).append(") ").append(steps.get(i)).append("\n");
        b.append("\n3. 출력  ·  결과 확인하기\n").append(out.isBlank()?"사용자가 마지막에 보거나 받을 결과는 무엇인가요?":out+" — 먼저 출력(결과)로 확인하세요.");
        b.append("\n\n4. 검증  ·  직접 시험하기\n").append(test);
        return b.toString();
    }
}
