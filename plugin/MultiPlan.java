package dev.naratmal;

import java.util.*;
import java.util.regex.*;

/** Preserve the order of the learner's clauses. Unrecognized actions stay in their own words. */
final class MultiPlan {
    private static final Pattern QUOTES=Pattern.compile("\"[^\"\\n]*\"|'[^'\\n]*'|“[^”\\n]*”|‘[^’\\n]*’");
    private static final Pattern BREAK=Pattern.compile(
        "\\R+|[;。!?]|(?<!\\d)\\.|\\.(?!\\d)|,(?=\\s*(?:그렇지|아니면|그 외|다음|그리고|이후))"+
        "|(?<=다),\\s*|(?<=하고|받고|내고|주고|읽고|빼고|넣고|적고|찾고|알리고|나누고|남기고|보이고|두고|시키고|담고),?\\s+"+
        "|(?<=받아|받으면|입력하면|입력해|받은 뒤|받은 후|받은 다음|구해|계산해|읽어|불러와)\\s+"+
        "|(?<=한 뒤)\\s+|(?<=한 후)\\s+|(?<=한 다음)\\s+|(?<=해서)\\s+|(?<=하여)\\s+"+
        "|,\\s*(?!\\d{3}(?:\\D|$))(?=(?:(?!입력|받아|받고)[^,。.!?\\n]){1,40}(?:이면|라면|하면|일 때|미만|이상|초과|이하))"+
        "|\\s+(?=아니면 |그렇지 않으면 |그 외에는 |그 외는 |이후 |마지막으로 )");
    private static final Pattern IF=Pattern.compile("일 경우|인 경우|할 경우|일 때|할 때|넘을 때|[가-힣](?<!화)면(?=\\s|,|$)");
    private static final Pattern ELSE=Pattern.compile("^(?:그렇지 않으면|아니면|그 외에는|그 외는|그 외|나머지는)\\s*");
    private static final Pattern RESULT=Pattern.compile("출력|표시|보여|알려|반환|저장|전송|보내|기록|알림|안내|통지|경고");
    private static final Pattern READ=Pattern.compile("입력\\s*(?:받|하|해|한)|받아|받고|받은|받으면|불러|읽어|읽고");
    static String mask(String s){
        return QUOTES.matcher(s).replaceAll(m->"○".repeat(m.group().length()));
    }
    private record Clause(String text,boolean linked){}
    private static List<Clause> clauses(String source){
        List<Clause> parts=new ArrayList<>();
        Matcher m=BREAK.matcher(mask(source));
        int start=0;
        do{
            boolean found=m.find();
            String part=Plan.tidy(source.substring(start,found?m.start():source.length()))
                .replaceFirst("^(?:[-•]|그리고|이후|그 다음|그다음|먼저|마지막으로|다음으로)\\s+","")
                .replaceAll("^,\\s*|,$","");
            boolean linked=found && part.endsWith("고") && m.group().matches(",?\\h+")
                && !source.substring(m.end()).matches("(?s)^(?:이후|마지막으로|그다음|그 다음|다음으로)\\s.*");
            if(!part.isBlank())parts.add(new Clause(part,linked));
            if(!found)break;
            start=m.end();
        }while(true);
        return parts;
    }
    private final Set<String> inputs=new LinkedHashSet<>(), outputs=new LinkedHashSet<>(), tests=new LinkedHashSet<>();
    private final Set<String> outcomes=new LinkedHashSet<>();
    private final List<String> steps=new ArrayList<>();
    private String subject="",pending="";
    private Plan.Comparison previous;
    private boolean branched,hasElse;
    private int conditions;
    private static String names(String raw){
        return raw.replaceFirst("^(?:사용자로부터|사용자에게서|사용자에게|사용자가|나는|내가)\\s*","")
            .replaceFirst("(?:을|를|를 각각|을 각각)$","").replaceAll("(?:과|와|하고|이랑|랑)\\s+",", ").strip();
    }
    static Plan.Analysis parse(String source,Map<String,String> labels,Map<PlanQuestion,String> answers){
        boolean custom=labels.containsKey("처리");
        String body=custom?labels.get("처리"):source.replaceAll("(?m)^\\h*\\d+[.)]\\h+","");
        List<Clause> parts=clauses(body);
        boolean multiple=Plan.LIMIT.matcher(mask(body)).results().limit(2).count()>1;
        boolean linked=body.matches("(?s).*(?:[.!?;\\n].+|아니면|그렇지|또는|이고 |그리고 ).*");
        boolean twoActions=parts.size()==2 && (custom || linked ||
            parts.stream().filter(x->READ.matcher(x.text()).find()).count()!=1);
        var inference=new PlanInference(mask(body),!custom,answers);
        if(!multiple && parts.size()<3 && !twoActions && !inference.active())return null;
        MultiPlan p=new MultiPlan();
        if(labels.containsKey("입력"))p.inputs.add(labels.get("입력"));
        for(Clause part:parts){
            if(!custom && part.text().matches("^(입력|출력)\\s*[:：].*"))continue;
            inference.before(mask(part.text()),p.steps,p.tests);
            p.accept(part.text(),part.linked(),inference.basis);
            inference.after(p.steps,p.inputs);
        }
        if(!labels.containsKey("입력"))inference.addInputs(p.inputs);
        if(!p.pending.isEmpty())p.steps.add(p.pending+"어떤 동작을 해야 할지 정하세요.");
        if(p.steps.isEmpty())p.steps.add("각 입력값을 결과에 어떻게 연결할지 정하세요.");
        if(p.branched){
            p.tests.add("각 조건이 참일 때와 거짓일 때를 시험하세요."+
                (p.hasElse?" 기본 동작도 확인하세요.":" 어느 조건에도 해당하지 않을 때의 동작을 정하세요."));
            if(p.conditions>1)p.tests.add("조건이 겹칠 때 하나만 적용할지 모두 적용할지 확인하세요.");
        }
        if(p.tests.isEmpty())p.tests.add("예시 값을 넣고 중간값과 최종 결과를 순서대로 확인하세요.");
        if(p.outputs.isEmpty())p.outputs.addAll(p.outcomes);
        return new Plan.Analysis(labels.getOrDefault("입력",String.join(", ",p.inputs)),List.copyOf(p.steps),
            labels.getOrDefault("출력",String.join("\n",p.outputs)),String.join("\n",p.tests),null,true);
    }
    private String condition(String raw,String basis){
        conditions++;
        Matcher m=Plan.LIMIT.matcher(mask(raw));
        List<String> rules=new ArrayList<>();
        boolean tier=false;
        int last=0;
        while(m.find()){
            String prefix=raw.substring(last,m.start()).strip();
            String join=prefix.matches(".*(?:또는|거나|혹은).*")?"또는":"그리고";
            Matcher name=Pattern.compile("((?:할인 후 |최종 |주문 |결제 |재고 )?[가-힣A-Za-z_][가-힣A-Za-z_0-9]*?)(?:이|가|은|는)$").matcher(prefix);
            if(name.find()&&!Set.of("이상","이하","미만","초과").contains(name.group(1))){
                subject=name.group(1).replace(" ","");
                if(subject.equals("재고"))subject="재고수량";
                if(inputs.isEmpty()&&steps.isEmpty())inputs.add(subject);
            }else if(subject.isEmpty())subject=inputs.size()==1&&!inputs.iterator().next().contains(",")?
                inputs.iterator().next().replace(" ",""):"비교할값";
            if(!basis.isEmpty()&&Objects.toString(m.group(3),"").matches("원?"))subject=basis;
            var c=Plan.compare(subject,m);
            if(last==0 && previous!=null && previous.variable().equals(subject)
                && previous.operator().charAt(0)==c.operator().charAt(0)){
                tier=true;
                tests.add("등급처럼 결과가 하나라면 가장 엄격한 조건부터 검사하고 처음 맞는 곳에서 멈추세요.");
            }
            previous=c;
            if(!rules.isEmpty())rules.add(join);
            rules.add(subject+" "+c.operator()+" "+c.amount());
            tests.add(subject+" "+c.amount()+Objects.toString(m.group(3),"")+" 바로 아래·같은 값·바로 위를 시험하세요. 같으면 "+
                (c.operator().contains("=")?"참":"거짓")+"이에요.");
            last=m.end();
        }
        if(raw.matches(".*(?:또는|거나|혹은|이고 |그리고 |면서 |이며 ).*"))
            tests.add("조건을 하나씩만 만족하는 경우도 확인하세요.");
        return (tier?"다음 기준":"조건")+" ‘"+raw+"’"+(rules.isEmpty()?"":" ("+String.join(" ",rules)+")")+" → ";
    }
    private void accept(String part,boolean linked,String basis){
        String masked=mask(part);
        Matcher read=READ.matcher(masked);
        Matcher when=IF.matcher(masked);
        Matcher otherwise=ELSE.matcher(masked);
        String prefix=pending;
        pending="";
        if(otherwise.find()){
            prefix="앞 조건에 해당하지 않으면 → ";
            part=part.substring(otherwise.end()).strip();
            branched=hasElse=true;
        }else if(when.find()&&!masked.startsWith("입력하면") &&
                 !masked.substring(0,when.end()).matches(".*(?:입력\\s*하면|받으면)$")){
            prefix=condition(part.substring(0,when.end()),basis);
            part=part.substring(when.end()).replaceFirst("^\\s*,?\\s*","");
            branched=true;
        }else if(prefix.isEmpty()&&read.find()&&read.start()>0){
            String value=names(part.substring(0,read.start()).strip());
            if(!value.isBlank())inputs.add(value);
            if(value.matches(".*(?:목록|여러|각각|학생별|상품별|내역).*")){
                steps.add("‘"+value+"’에서 한 항목씩 꺼내 처리하세요.");
                tests.add("빈 목록과 여러 항목이 있는 목록을 모두 시험하세요.");
            }
            if(value.contains("비밀번호"))steps.add("연습용 값만 쓰고 비밀번호는 출력하지 마세요.");
            return;
        }
        if(part.isBlank()){pending=prefix;return;}
        masked=mask(part);
        String help="";
        if(masked.contains("평균")&&!RESULT.matcher(masked).find()){
            subject="평균";
            help="개수가 0인지 먼저 확인하고 합계 / 개수로 평균을 구하세요.";
            tests.add("값이 하나도 없을 때 나누기를 건너뛰는지 확인하세요.");
        }else if(masked.matches(".*(?:합계|총합|합산|모두 더).*")&&!RESULT.matcher(masked).find()){
            subject="합계";
            help="합계를 0에서 시작해 한 항목씩 더하세요.";
        }else if(masked.matches(".*(?:단가|가격).*수량.*|.*수량.*(?:단가|가격).*")&&masked.contains("곱")){
            help="한 항목의 금액은 단가 * 수량으로 구하세요.";
        }else if(masked.matches(".*(?:나누|나눠).*"))help="나누는 값이 0이면 계산을 건너뛰세요.";
        else if(masked.contains("중단")||masked.contains("종료")){
            help="여기서 처리를 끝내고 뒤의 동작을 실행하지 마세요.";
            tests.add("중단한 경우 이후의 저장이나 값 변경이 일어나지 않는지 확인하세요.");
        }else if(masked.contains("정렬"))help="어떤 값을 기준으로 오름차순 또는 내림차순으로 정렬할지 정하세요.";
        else if(masked.contains("저장"))help="저장할 값이 비었거나 이미 있는 경우도 확인하세요.";
        else if(masked.matches(".*무료\\s*배송.*|.*배송비.*(?:면제|무료).*"))help="배송비를 0원으로 정하세요.";
        else if(masked.contains("할인")&&!masked.matches(".*할인(?:을|은)?\\s*(?:안|없|하지 않|제외|없이).*")){
            Matcher rate=Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%").matcher(masked);
            if(rate.find())help="할인액은 기준금액 * "+rate.group(1)+" / 100으로 구하고 원래 금액에서 빼세요.";
        }
        String outcome=prefix.replaceFirst(" \\([^()]+\\) → "," → ")+part;
        if(RESULT.matcher(masked).find() || (!prefix.isEmpty() && masked.matches("[가-힣A-Za-z0-9_○]{1,16}")))
            outputs.add(outcome);
        else if(!prefix.isEmpty())outcomes.add(outcome);
        steps.add(prefix+part+(help.isEmpty()?"":" — "+help));
        if(linked && !prefix.isEmpty())pending=prefix;
    }
}
