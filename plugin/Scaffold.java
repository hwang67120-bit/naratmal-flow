package dev.naratmal;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import static dev.naratmal.PlanQuestion.*;

/** Emit only trusted syntax, normalized numbers and numbered exercise slots. */
final class Scaffold {
    static final String HEADER="# 나랏말 빈칸 연습";
    private static final Pattern SLOT=Pattern.compile("빈칸_[1-9]\\d*");
    record Gap(int start,int end){}
    static List<Gap> gaps(String text){
        if(!text.startsWith(HEADER))return List.of();
        List<Gap> result=new ArrayList<>();
        var scan=new Han.Scan();
        for(scan.start(text);scan.kind!=null;scan.advance())
            if((scan.kind==Han.WORD||scan.kind==Han.CALL)&&SLOT.matcher(scan.getTokenText()).matches())
                result.add(new Gap(scan.a,scan.b));
        return result;
    }
    private final StringBuilder code=new StringBuilder();
    private final Plan.Analysis plan;
    private final PlanQuestion.Session session;
    private final String goal;
    private final List<Part> parts=new ArrayList<>();
    private int start;
    private record Part(int from,int to,String name,String args,String result,String purpose,String indent,boolean predicate){}
    private void part(String name,String args,String result,String purpose){
        capture(name,args,result,purpose,false);
    }
    private void capture(String name,String args,String result,String purpose,boolean predicate){
        parts.add(new Part(start,code.length(),name,args,result,purpose,
            code.indexOf("    ",start)==start?"    ":"",predicate));
        start=code.length();
    }
    private int count;
    private Scaffold(String source){
        session=PlanQuestion.read(source);
        goal=MultiPlan.mask(session.goal()).replaceAll("\\s+","");
        plan=Plan.analyze(source);
    }
    static String generate(String source){
        String error=HintDeck.validate(source);
        return error.isEmpty()?new Scaffold(source).build(source):error;
    }
    static String functions(String source){
        String error=HintDeck.validate(source);
        if(!error.isEmpty())return error;
        var builder=new Scaffold(source);
        return builder.split(builder.build(source));
    }
    private String split(String flat){
        if(parts.isEmpty())return flat;
        int header=flat.indexOf("\n# 2. 처리 ·")+1;
        int cursor=flat.indexOf('\n',header)+1;
        StringBuilder out=new StringBuilder(flat.substring(0,cursor).replaceFirst(HEADER,HEADER+" · 기능별 함수"));
        out.append("# 구현 순서 · 먼저 각 함수를 채우고 아래쪽 실행 순서에서 연결을 확인하세요.\n");
        out.append("# ").append(String.join(" → ",parts.stream().map(Part::name).toList())).append("\n");
        StringBuilder calls=new StringBuilder("\n# 실행 순서 · 함수가 돌려준 값을 다음 단계에 전달해요.\n");
        int index=0;
        for(Part p:parts){
            String signature=p.name+"("+p.args+")";
            String body=flat.substring(p.from,p.to).stripTrailing();
            out.append("\n# ").append(++index).append(") ").append(p.purpose).append("\n");
            out.append("# 받는 값 · ").append(p.args).append("   →   돌려주는 값 · ").append(p.result).append('\n');
            out.append("함수 ").append(signature).append(":\n");
            calls.append(flat,cursor,p.from).append(p.indent);
            if(p.predicate){
                out.append("    반환 ").append(body).append('\n');
                calls.append(signature);
            }else{
                for(String line:body.split("\n"))out.append("    ").append(line.substring(p.indent.length())).append('\n');
                out.append("    반환 ").append(p.result).append('\n');
                calls.append(p.result).append(" = ").append(signature).append('\n');
            }
            cursor=p.to;
        }
        return out.append(calls).append(flat.substring(cursor)).toString();
    }
    private void line(String text){code.append(text).append('\n');}
    private void note(String text){line("# "+text.replaceAll("\\R","\n# "));}
    private String gap(){return "빈칸_"+(++count);}
    private void fill(String name,String hint){line(name+" = "+gap()+"  # "+Plan.tidy(hint));}
    private String answer(PlanQuestion q){return q.rule(session.answers().getOrDefault(q,""));}
    private static String number(String n){return new BigDecimal(n).stripTrailingZeros().toPlainString();}
    private String build(String source){
        line(HEADER);
        note(Scenario.goalComment(source));
        note("빈칸_1처럼 표시된 이름 전체를 값이나 식으로 바꾸세요. 우클릭 → 나랏말 다음 빈칸");
        note("중간에도 우클릭 → 나랏말 빈칸 검사 및 피드백으로 확인할 수 있어요.");
        for(String step:plan.steps())if(step.startsWith("[확인]"))note(step);
        line("");
        note("1. 입력 · 예시 값부터 넣어 보세요.");
        if(goal.contains("처리:")||goal.contains("처리："))general();
        else if(goal.contains("합격")&&!goal.contains("합격자")&&goal.matches(".*(점수|평균|성적).*"))exam();
        else if(goal.contains("재고")&&goal.matches(".*(주문|구매|출고|판매|요청)수량.*")&&goal.matches(".*(차감|남은재고|출고).*"))stock();
        else if(goal.matches(".*(결제금액|결제액|총액|배송비|무료배송).*")&&goal.matches(".*(상품|가격|단가|주문|할인|배송|결제).*"))order();
        else general();
        line("");
        note("4. 검증 · "+plan.test());
        return code.toString();
    }
    private void exam(){
        boolean average=goal.contains("평균")&&!goal.matches(".*평균(점수)?[을를]?입력.*");
        String value=average?"평균":"점수";
        fill(average?"점수들":value,average?"점수 목록을 넣으세요. 예) [50, 70]":"시험할 점수를 넣으세요.");
        boolean attendance=goal.contains("출석률");
        if(attendance)fill("출석률","백분율을 숫자로 넣으세요. 예) 85");
        note("2. 처리 · "+(average?"평균을 구한 다음 ":"")+"합격 기준과 비교하세요.");
        String indent=average?"    ":"";
        if(average){
            line("만약 길이(점수들) > 0:");
            start=code.length();
            fill("    평균","합계(점수들)와 길이(점수들)를 이용하세요.");
            part("평균구하기","점수들","평균","점수 개수로 나누어 평균 구하기");
        }
        var m=Plan.LIMIT.matcher(goal);
        String rule=answer(PASS);
        if(rule.isEmpty()&&!goal.contains("출석")&&m.results().limit(2).count()==1){
            m.reset().find();
            var c=Plan.compare(value,m);
            rule=c.operator()+" "+c.amount();
        }
        if(!rule.isEmpty())rule=rule.split(" ")[0]+" "+number(rule.split(" ")[1]);
        String condition=rule.isEmpty()?"":value+" "+rule;
        if(attendance){
            // Only reuse a restricted comparison, never arbitrary text from the goal.
            String cmp="(?:>=|<=|>|<) -?(?:0|[1-9]\\d*)(?:\\.\\d+)?";
            var pair=Pattern.compile("\\(("+value+" "+cmp+" (?:그리고|또는) 출석률 "+cmp+")\\) →");
            for(String step:plan.steps()){
                var match=pair.matcher(step);
                if(match.find()&&step.contains("합격"))condition=match.group(1);
            }
            if(!condition.contains("출석률"))condition="";
        }
        if(condition.isEmpty())note("합격 기준 전체를 조건식으로 적으세요. "+(attendance?"출석률 조건도 포함하세요.":""));
        start=code.length();
        line(indent+"만약 "+(condition.isEmpty()?gap():condition)+":");
        fill(indent+"    결과","합격일 때 보여 줄 문구를 따옴표로 감싸세요.");
        line(indent+"아니면:");
        fill(indent+"    결과","기준을 충족하지 못할 때 보여 줄 문구");
        part("합격판정하기",value+(attendance?", 출석률":""),"결과","기준에 따라 보여 줄 문구 정하기");
        if(average){
            line("아니면:");
            fill("    결과","점수 목록이 비어 있을 때 안내할 문구");
        }
        output("결과");
    }
    private void stock(){
        fill("재고","현재 남은 수량");
        fill("주문수량","요청한 수량");
        note("2. 처리 · 주문 가능한지 먼저 확인하세요.");
        code.append("만약 ");
        start=code.length();
        code.append(gap());
        capture("주문가능한가","재고, 주문수량","주문 가능 여부","주문 수량이 양수이고 재고 이하인지 판단하기",true);
        line(":  # 주문수량이 양수이고 재고 이하인지 비교하세요.");
        start=code.length();
        fill("    결과","차감 후 남은 재고를 계산하세요.");
        part("남은재고구하기","재고, 주문수량","결과","출고 후 남는 수량 계산하기");
        line("아니면:");
        fill("    결과",answer(STOCK).isBlank()?"수량이 잘못됐거나 부족하면 어떻게 할까요?":answer(STOCK));
        output("결과");
    }
    private void order(){
        boolean product=goal.matches(".*(단가|가격).*")&&goal.contains("수량");
        boolean multiple=product&&goal.matches(".*(여러|목록|상품별|장바구니).*");
        boolean discount=goal.contains("할인")&&!goal.matches(".*할인(을|은)?(없이|하지않|없|제외).*");
        boolean shipping=goal.matches(".*(배송비|무료배송|배송료).*")&&!goal.contains("배송비제외");
        boolean member=goal.contains("회원");
        String method=answer(METHOD);
        if(multiple)fill("상품들","단가와 수량의 쌍을 목록으로 넣으세요. 예) [(1000, 2)]");
        else if(product){fill("단가","상품 한 개 가격");fill("수량","구매할 개수");}
        else fill("주문금액","할인 전 금액");
        if(member)fill("회원여부","참 또는 거짓");
        if(method.equals("입력"))fill("배송비","직접 입력할 배송비");
        if(goal.contains("쿠폰"))fill("쿠폰금액","사용할 쿠폰의 금액");
        if(goal.contains("포인트"))fill("사용포인트","사용할 포인트");
        note("2. 처리 · 중간값을 한 줄씩 계산하세요.");
        start=code.length();
        if(multiple){
            line("주문금액 = 0");
            line("반복 상품을 상품들에서:");
            line("    단가, 수량 = 상품");
            line("    주문금액 += "+gap()+"  # 한 상품의 금액을 더하세요.");
        }else if(product)fill("주문금액","단가와 수량으로 구하세요.");
        if(product)part("주문금액구하기",multiple?"상품들":"단가, 수량","주문금액","구매할 상품의 금액 계산하기");
        if(discount){
            String rule=answer(DISCOUNT);
            Matcher rate=Pattern.compile("(\\d+(?:\\.\\d+)?)%할인").matcher(goal);
            if(rule.isEmpty()&&rate.find())rule="기준금액 * "+rate.group(1)+" / 100";
            boolean conditional=member||goal.matches(".*(이면|하면|이상|초과).{0,12}할인.*");
            String indent=conditional?"    ":"";
            if(conditional){
                line("할인액 = 0");
                line("만약 "+(goal.matches(".*회원(이면|만|에게|인경우|은).{0,10}할인.*")&&!goal.contains("비회원")?"회원여부":gap())+":");
            }
            if(rule.isEmpty())fill(indent+"할인액","시나리오에 맞는 할인 계산식");
            else if(rule.startsWith("기준금액"))line(indent+"할인액 = "+gap()+" * "+number(rule.split(" ")[2])+" / 100  # 할인 기준 금액을 넣으세요.");
            else line(indent+"할인액 = "+number(rule));
            part("할인액구하기",member?"주문금액, 회원여부":"주문금액","할인액","할인 규칙으로 깎아 줄 금액 구하기");
            fill("할인후금액","주문금액에서 할인액을 빼세요.");
            part("할인적용하기","주문금액, 할인액","할인후금액","할인을 반영한 금액 계산하기");
        }
        if(shipping&&!method.equals("입력")){
            if(method.matches("배송비 = \\d+"))line("배송비 = "+number(method.substring(method.indexOf('=')+1).strip()));
            else if(goal.matches(".*(무료배송|배송비.{0,6}(무료|면제)).*")){
                String basis=answer(BASIS);
                if(basis.isEmpty()&&goal.contains("할인후"))basis="할인후금액";
                String target=!discount||basis.equals("할인전금액")?"주문금액":basis;
                String condition="";
                var limit=Plan.LIMIT.matcher(goal);
                while(limit.find()){
                    String tail=goal.substring(limit.end());
                    if(!tail.matches("^(이면|일때|면|인경우)?[,，]?(무료배송|배송비.{0,6}(무료|면제)).*"))continue;
                    var cmp=Plan.compare(target,limit);
                    if(!target.isBlank())condition=target+" "+cmp.operator()+" "+cmp.amount();
                }
                line("만약 "+(condition.isEmpty()?gap():condition)+":  # 무료 배송 조건");
                line("    배송비 = 0");
                line("아니면:");
                String fee=answer(FEE);
                var amount=Pattern.compile("배송비[는가를]?(\\d[\\d,]*[천만]?원)").matcher(goal);
                if(fee.isEmpty()&&amount.find())fee=FEE.rule(amount.group(1));
                if(fee.isBlank())fill("    배송비","유료 배송 금액");
                else line("    배송비 = "+number(fee));
            }else fill("배송비",method.isBlank()?"배송비를 정하는 식":method);
            String basis=answer(BASIS);
            String params=!discount||basis.equals("할인전금액")||goal.contains("할인전")?"주문금액":
                basis.equals("할인후금액")||goal.contains("할인후")?"할인후금액":"주문금액, 할인후금액";
            if(member&&goal.matches(".*회원.{0,6}무료배송.*"))params+=", 회원여부";
            part("배송비정하기",params,"배송비","배송 조건에 맞는 비용 정하기");
        }
        if(goal.matches(".*(결제|총액|최종금액).*")){
            fill("최종결제금액",answer(PAYMENT).isBlank()?(discount?"할인후금액":"주문금액")+(shipping?"에 배송비를 더하세요.":"을 이용하세요."):answer(PAYMENT));
            String params=(discount?"할인후금액":"주문금액")+(shipping?", 배송비":"")
                +(goal.contains("쿠폰")?", 쿠폰금액":"")+(goal.contains("포인트")?", 사용포인트":"");
            part("결제금액구하기",params,"최종결제금액","모든 조정 항목을 한 번씩 반영하기");
            output("최종결제금액");
        }else output(shipping?"배송비":"주문금액");
    }
    private void output(String value){
        note("3. 출력 · "+plan.output());
        line("출력("+value+")");
        if(goal.matches(".*(저장|전송|기록).*"))line(gap()+"  # 저장 또는 전송할 동작을 직접 작성하세요.");
    }
    private static String purpose(String step,int i){
        String verb=step.contains("정렬")?"정렬하기":step.contains("검색")?"검색하기":
            step.contains("저장")?"저장하기":step.contains("합계")?"합계구하기":
            step.contains("평균")?"평균구하기":step.contains("나누")?"나누기계산하기":
            step.contains("조건")||step.contains("검사")||step.contains("확인")?"조건확인하기":"처리하기";
        return "단계"+i+verb;
    }
    private void general(){
        String[] names=plan.input().split("[,;]",-1);
        StringJoiner params=new StringJoiner(", ");
        for(int n=0;n<names.length;n++)params.add("입력값"+(n+1));
        for(int i=0;i<names.length;i++)fill("입력값"+(i+1),names[i].isBlank()?"필요한 값":names[i]);
        note("2. 처리 · 앞에서 구한 값을 다음 식에 사용하세요.");
        int i=0;
        for(String step:plan.steps()){
            if(step.startsWith("[확인]"))continue;
            note(step);
            start=code.length();
            if(step.startsWith("조건 ‘")||step.startsWith("다음 기준 ‘")){
                line("만약 "+gap()+":");
                fill("    단계"+(++i),"조건을 만족할 때의 값");
                line("아니면:");
                fill("    단계"+i,"그 외의 값");
            }else fill("단계"+(++i),"이 단계에서 구할 값이나 식");
            String args=params.toString()+(i>1?", 단계"+(i-1):"");
            part(purpose(step,i),args,"단계"+i,Plan.tidy(step));
        }
        note("3. 출력 · "+plan.output());
        line("출력("+gap()+")  # 마지막에 보여 줄 값");
    }
}
