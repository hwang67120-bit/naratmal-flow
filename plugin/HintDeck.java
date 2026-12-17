package dev.naratmal;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

/** One learning session. Only explicit requests expose more detail. */
final class HintDeck {
    static final String[] STAGES={"1. 입력","2. 처리","3. 출력","4. 검증"};
    static final String[] LEVELS={"생각해 보기","방향 잡기","빈칸 채우기"};
    private static final Pattern GOAL=Pattern.compile("(?m)^\\h*#\\h*내 목표\\h*[—:：-]\\h*([^\\r\\n]+(?:\\R\\h*# 이어지는 목표 — [^\\r\\n]+)*)");
    private static String goalText(String block){
        return block.replaceAll("\\R\\h*# 이어지는 목표 — ","\n").strip();
    }
    private final List<List<String>> cards;
    private final int[] levels=new int[STAGES.length];
    private int stage;

    static String seed(String selected,String document){
        if(selected!=null&&!selected.isBlank()){
            var goal=GOAL.matcher(selected);
            if(goal.find())return goalText(goal.group(1));
            return selected.replaceAll("(?m)^\\h*#\\h?","").strip();
        }
        var goal=GOAL.matcher(document);
        return goal.find()?goalText(goal.group(1)):"";
    }
    static String validate(String source){
        source=PlanQuestion.read(source).goal();
        if(source.isBlank())return "먼저 만들고 싶은 기능을 한 문장으로 적어 주세요.";
        if(source.length()>1500)return "한 번에 한 기능씩 1,500자 이내로 적어 주세요.";
        return "";
    }
    HintDeck(String source){
        String error=validate(source);
        if(!error.isEmpty())throw new IllegalArgumentException(error);
        var plan=Plan.analyze(source);
        var cmp=plan.comparison();
        String input=plan.input().isBlank()?"직접 정한 입력값":plan.input();
        String output=plan.output().isBlank()?"사용자에게 보여 줄 결과":plan.output();
        String variable=input.replace(" ","");
        if(!variable.matches("[가-힣A-Za-z_][가-힣A-Za-z_0-9]{0,15}") ||
           Han.keywords.contains(variable)||Han.tools.contains(variable)||Han.constants.contains(variable))
            variable="입력값";
        boolean custom=source.matches("(?s).*(?:^|[\\s,;])처리\\s*[:：].*")||source.matches("(?s)^처리\\s*[:：].*");
        boolean average=!custom&&source.contains("평균");
        boolean sum=!custom&&source.matches("(?s).*(합계|합산|더해|더하|합을).*");
        boolean pair=sum&&(source.contains("두 수")||source.contains("두 숫자"));
        boolean greeting=!custom&&source.contains("인사");
        boolean privateData=source.contains("비밀번호")||source.contains("로그인");
        boolean list=average||sum&&!pair;
        if(cmp!=null&&!average&&!sum&&cmp.variable().matches("[가-힣A-Za-z_][가-힣A-Za-z_0-9]*"))
            variable=cmp.variable();
        String inputBlank=list?"값들 = [___, ___]":pair?"첫번째 = ___\n두번째 = ___":variable+" = ___";
        String prep="먼저 ‘"+input+"’에 예시 값을 넣어 보세요. 숫자와 글자 중 어느 쪽이 어울리나요?";
        if(privateData){
            prep="가상의 연습 계정을 사용하세요. 실제 비밀번호를 입력하거나 화면에 표시하지 마세요.";
            inputBlank="연습아이디 = \"___\"\n연습암호 = \"___\"";
        }else if(list)prep="‘"+input+"’을 한 목록에 담아 보세요. 값이 하나도 없을 때도 생각해 보세요.";
        else if(greeting)inputBlank="이름 = \"___\"";
        String approach=plan.steps().get(0);
        String skeleton="# 어떤 계산을 해야 할까요?\n결과 = ___";
        String check="평소와 다른 입력 하나를 골라 결과가 바뀌는지 확인하세요.";
        String exercise="시험할 값  ___\n예상 결과  ___\n실제 결과  ___\n처음 예상과 달라진 줄  ___";
        if(average){
            approach="합계를 구한 뒤 개수로 나눠요. 개수가 0일 때는 나누면 안 돼요.";
            skeleton="만약 길이(값들) > 0:\n    평균 = 합계(값들) / ___\n아니면:\n    ___";
            check="10과 20으로 평균을 예상하고 빈 목록도 시험하세요.";
        }else if(sum){
            approach=pair?"두 변수에 저장한 숫자를 더해 새 이름에 담아 보세요.":"누적을 0에서 시작하고 값을 하나씩 더해 보세요.";
            skeleton=pair?"결과 = 첫번째 + ___":"누적 = 0\n반복 수를 값들에서:\n    누적 += ___";
            check=pair?"두 수 중 하나가 0이면 어떤 값이 남을까요?":"빈 목록과 숫자 하나만 든 목록으로 시험하세요.";
        }else if(greeting){
            approach="이름 뒤에 인사말을 이어 붙이세요.";
            skeleton="결과 = 이름 + \"___\"";
        }else if(privateData){
            approach="아이디와 암호 두 조건이 모두 맞아야 하는지 생각해 보세요.";
            skeleton="만약 ___ 그리고 ___:\n    결과 = \"___\"\n아니면:\n    결과 = \"___\"";
        }else if(!custom&&source.matches("(?s).*(곱해|곱하|단가.*수량|가격.*수량).*")){
            skeleton="결과 = ___ * ___";
        }
        if(cmp!=null){
            String op=cmp.operator();
            String side=op.startsWith(">")?"큰":"작은";
            String rule="기준 "+cmp.amount()+"보다 "+side+" 값을 찾으세요. "+
                (op.contains("=")?"기준과 같은 값도 포함해요.":"기준과 같은 값은 제외해요.");
            approach=(average||sum?approach+"\n":"")+rule;
            String branch="만약 "+cmp.variable()+" ___ "+cmp.amount()+":\n    결과 = ___\n아니면:\n    결과 = ___";
            if(average) skeleton=skeleton.replace(" / ___"," / ___\n    "+branch.replace("\n","\n    "));
            else if(sum)skeleton+="\n"+branch.replace("만약 "+cmp.variable()+" ","만약 "+(pair?"결과":"누적")+" ");
            else skeleton=branch;
            BigDecimal center=new BigDecimal(cmp.amount());
            BigDecimal delta=BigDecimal.ONE.movePointLeft(Math.max(0,center.scale()));
            check="기준과 같은 값도 조건에 들어갈까요? 바로 아래와 위도 비교하세요.";
            exercise="세 값의 조건 결과를 참 또는 거짓으로 적어 보세요.\n"+
                center.subtract(delta).toPlainString()+" → ___\n"+cmp.amount()+" → ___\n"+
                center.add(delta).toPlainString()+" → ___\n\n"+plan.test();
        }
        if(plan.detailed()){
            if(!privateData){
                prep="‘"+input+"’을 준비하고 각 값에 예시를 하나씩 넣어 보세요.";
                inputBlank="입력값 이름  ___\n예시 값  ___\n다음에 필요한 값  ___";
            }
            approach=String.join("\n→ ",plan.steps());
            skeleton="먼저 할 일  ___\n그 결과로 판단하거나 계산할 일  ___\n다음 단계에 넘길 값  ___";
            check=plan.test();
        }
        cards=List.of(
            List.of("이 기능을 시작할 때 아직 모르는 값은 무엇인가요?",prep,inputBlank),
            List.of(cmp==null?"입력을 결과로 바꾸기 위해 가장 먼저 할 일은 무엇인가요?":
                "어떤 값을 기준과 비교하나요? 정확히 같을 때 어느 쪽으로 갈까요?",approach,skeleton),
            List.of("사용자가 마지막에 확인해야 하는 것은 무엇인가요?",
                    privateData?"로그인 성공 여부만 표시하세요. 암호를 표시하지 마세요.":
                    "‘"+output+"’에 해당하는 값을 찾으세요. 모든 경우에 값이 정해지는지 확인하세요.",
                    "출력(\"___\", ___)\n\n따옴표 안에는 설명을, 다음 칸에는 결과를 저장한 변수 이름을 써 보세요."),
            List.of("실행하기 전에 결과를 손으로 예상해 볼까요?",check,exercise));
    }
    int level(){return levels[stage];}
    void choose(int next){stage=java.util.Objects.checkIndex(next,STAGES.length);}
    void more(){levels[stage]=Math.min(LEVELS.length-1,level()+1);}
    void less(){levels[stage]=Math.max(0,level()-1);}
    void reset(){java.util.Arrays.fill(levels,0);}
    String text(){return cards.get(stage).get(level());}
}
