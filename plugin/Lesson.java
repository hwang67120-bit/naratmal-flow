package dev.naratmal;

import java.util.List;
import java.util.stream.Collectors;

/** One goal, four independently selectable levels. Completion is the learner's own assessment. */
record Lesson(String goal,int level,int completed,String independentFile) {
    static final String[] NAMES={"1. 설명과 빈칸","2. 함수 연결","3. 흐름만 보기","4. 혼자 구현"};
    static final String[] TASKS={
        "줄마다 설명을 읽고 빈칸을 채우세요. 우클릭 → 빈칸 검사 및 피드백으로 고칠 곳을 찾으세요.",
        "각 함수의 매개변수와 반환값을 따라가며 설명 없이 빈칸을 채우세요. 실행 전 결과를 예측해 보세요.",
        "입력·처리·출력 순서만 보고 직접 코드를 쓰세요. 시나리오 비교에서 빠진 요구사항을 확인하세요.",
        "목표만 보고 처음부터 구현하세요. 자동 테스트에서 경계값을 확인하고 결과가 나온 이유를 설명해 보세요."
    };
    static final String[] CHECKS={
        "각 빈칸에 그 값을 넣은 이유를 설명할 수 있어요.",
        "어느 함수가 어떤 값을 다음 함수에 넘기는지 설명할 수 있어요.",
        "코드 뼈대 없이 입력·처리·출력을 구현했어요.",
        "빈 파일에서 구현하고 예외 상황까지 직접 확인했어요."
    };
    Lesson{
        if(level<0||level>=NAMES.length||completed<0||completed>=1<<NAMES.length)
            throw new IllegalArgumentException("학습 단계 범위");
    }
    static String normalize(String source){
        var session=PlanQuestion.read(source);
        String goal=session.goal().lines().map(Plan::tidy).filter(s->!s.isEmpty()).collect(Collectors.joining("\n"));
        return new PlanQuestion.Session(goal,session.answers()).save();
    }
    static Lesson begin(String goal){return new Lesson(normalize(goal),0,0,"");}
    Lesson choose(int next){return new Lesson(goal,next,completed,independentFile);}
    Lesson mark(boolean done){
        int bit=1<<level;
        return new Lesson(goal,level,done?completed|bit:completed&~bit,independentFile);
    }
    Lesson bind(String url){return new Lesson(goal,level,completed,url);}
    boolean done(){return (completed & (1<<level))!=0;}
    Lesson change(String source){
        String next=normalize(source);
        return next.equals(goal)?this:begin(next);
    }
    String goalFor(String file,String source){
        String embedded=HintDeck.seed(null,source);
        if(!embedded.isBlank())return embedded;
        return !file.isBlank()&&file.equals(independentFile)?goal:"";
    }
    String serialize(){return level+"\n"+completed+"\n"+independentFile+"\n"+goal;}
    static Lesson restore(String saved){
        if(saved!=null){
            String[] fields=saved.split("\n",4);
            try{
                if(fields.length==4&&HintDeck.validate(fields[3]).isEmpty())
                    return new Lesson(fields[3],Integer.parseInt(fields[0]),Integer.parseInt(fields[1]),fields[2]);
            }catch(IllegalArgumentException ignored){/* Fall back to a fresh lesson for damaged settings. */}
        }
        return begin("");
    }
    String starter(){
        if(!HintDeck.validate(goal).isEmpty())return "";
        return switch(level){
            case 0 -> Scaffold.generate(goal);
            case 1 -> {
                // Keep the goal, header and numbered slots so grading and tests still work.
                List<String> lines=Scaffold.functions(goal).lines().toList();
                StringBuilder out=new StringBuilder();
                for(String s:lines){
                    if(s.startsWith("#")){
                        if(s.startsWith(Scaffold.HEADER)||s.startsWith("# 내 목표 —")||
                           s.startsWith("# 이어지는 목표 —")||s.startsWith("# [확인]")||s.startsWith("# 실행 순서"))
                            out.append(s).append('\n');
                    }else{
                        String code=s.split("#",2)[0].stripTrailing();
                        if(!code.isEmpty()||out.length()<2||out.charAt(out.length()-2)!='\n')out.append(code).append('\n');
                    }
                }
                yield out.toString().stripTrailing()+"\n";
            }
            case 2 -> "# "+Scenario.goalComment(goal).replaceAll("\\R","\n# ")+
                "\n\n# 1. 입력\n\n\n# 2. 처리\n\n\n# 3. 출력\n\n\n# 4. 검증\n";
            default -> "";
        };
    }
}
