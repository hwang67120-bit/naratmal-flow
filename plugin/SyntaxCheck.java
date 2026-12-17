package dev.naratmal;

import com.intellij.psi.TokenType;
import java.util.*;

/** Local checks over logical statements, with UTF-16 editor offsets. */
final class SyntaxCheck {
    record Edit(int from,int to,String replacement,String title) {
        String apply(String text){return text.substring(0,from)+replacement+text.substring(to);}
    }
    record Problem(int from,int to,String message,Edit edit){}
    private record Token(int start,int end,String word){}
    private record Block(int column,String owner){}
    private static final Map<String,String> PAIRS=Map.of("(",")","[","]","{","}");
    private static final Set<String> HEAD=Set.of("만약","아니면","아니고만약","아니면만약","동안","함수","클래스","반복","시도","예외","마지막에");
    private static final Set<String> IF=Set.of("만약","아니고만약","아니면만약","동안");
    private static final Set<String> ELSE=Set.of("아니고만약","아니면만약","아니면");
    private static final Set<String> LOOP=Set.of("반복","동안","for","while");
    private static final Set<String> SCOPE=Set.of("함수","클래스","def","class");
    private static final Set<String> ENGLISH=Set.of("if","elif","else","for","while","class","def","try","except","finally","with","async","match","case");
    private static final Set<String> TRAILING=Set.of("=","+","-","/","%","<",">","그리고","또는","부정","이상","이하","초과","미만","같다","다르다");
    private final List<Problem> issues=new ArrayList<>();
    private final Deque<Block> blocks=new ArrayDeque<>();
    private final Map<Integer,String> siblings=new HashMap<>();
    private final List<Token> line=new ArrayList<>();
    private final Deque<Token> brackets=new ArrayDeque<>();
    private final String source;
    private Token pending;
    private int column;
    private boolean broken;
    private SyntaxCheck(String source){
        this.source=source;
        blocks.push(new Block(0,""));
    }
    static List<Problem> inspect(String source,Runnable cancel){
        var check=new SyntaxCheck(source);
        check.scan(cancel);
        return List.copyOf(check.issues);
    }
    private void report(Token t,String message){report(t,message,null);}
    private void report(Token t,String message,Edit edit){
        if(issues.size()<80)issues.add(new Problem(t.start,t.end,message,edit));
    }
    private void scan(Runnable cancel){
        var lexer=new Han.Scan();
        lexer.start(source);
        int count=0;
        while(lexer.kind!=null && issues.size()<80){
            if((count++&255)==0)cancel.run();
            if(lexer.kind==TokenType.WHITE_SPACE){
                if(brackets.isEmpty() && !line.isEmpty() && lexer.getTokenText().contains("\n")){
                    var last=line.get(line.size()-1);
                    if(last.word.equals("\\") && !broken)line.remove(line.size()-1);
                    else finish();
                }
            }else if(lexer.kind!=Han.NOTE){
                String value=lexer.kind==Han.TEXT?"<문자열>":lexer.getTokenText();
                Token t=new Token(lexer.a,lexer.b,value);
                if(!lexer.closed){
                    report(t,"문자열을 시작한 따옴표와 같은 따옴표로 닫아 주세요.");
                    brackets.clear();broken=true;
                }
                if(brackets.isEmpty()){
                    if(line.isEmpty())column=indent(t.start);
                    line.add(t);
                }
                if(PAIRS.containsKey(value))brackets.push(t);
                else if(PAIRS.containsValue(value)){
                    if(brackets.isEmpty()){
                        report(t,"짝이 없는 닫는 괄호예요. 앞쪽의 여는 괄호를 확인하세요.");
                        broken=true;
                    }else{
                        String expected=PAIRS.get(brackets.pop().word);
                        if(!value.equals(expected)){
                            report(t,"괄호의 짝이 맞지 않아요. '"+expected+"'로 닫아 주세요.",
                                new Edit(t.start,t.end,expected,"닫는 괄호를 "+expected+"로 바꾸기"));
                            broken=true;
                        }
                        if(brackets.isEmpty())line.add(t);
                    }
                }
            }
            lexer.advance();
        }
        if(!brackets.isEmpty()){
            Token t=brackets.peek();
            report(t,"이 괄호를 닫는 '"+PAIRS.get(t.word)+"'가 필요해요.");
        }else{
            finish();
            if(pending!=null)report(pending,"이 줄 아래에 들여쓴 코드가 필요해요. 아직 비워 둘 때는 '통과'를 적으세요.");
        }
    }
    private int indent(int start){
        int col=0;
        for(int i=source.lastIndexOf('\n',start-1)+1;i<start;i++)
            col=source.charAt(i)=='\t'?(col/8+1)*8:col+1;
        return col;
    }
    private void finish(){
        if(line.isEmpty())return;
        var first=line.get(0);
        if(pending!=null){
            if(column>blocks.peek().column)blocks.push(new Block(column,pending.word));
            else report(first,"위의 '"+pending.word+"' 안에서 실행할 줄이에요. 앞에 공백 4칸을 더 넣어 보세요.");
            pending=null;
        }else if(column>blocks.peek().column){
            report(first,"예상하지 못한 들여쓰기예요. 앞줄과 같은 단계라면 시작 위치를 맞추세요.");
            blocks.push(new Block(column,""));
        }
        while(column<blocks.peek().column) siblings.remove(blocks.pop().column);
        if(column!=blocks.peek().column){
            report(first,"들여쓰기 위치가 맞지 않아요. 앞에서 사용한 단계에 맞추세요.");
            blocks.push(new Block(column,""));
        }
        String prev=siblings.put(column,first.word);
        if(!broken)statement(first,prev==null?"":prev);
        line.clear();broken=false;
    }
    private void statement(Token first,String previous){
        String head=first.word;
        int n=line.size();
        Token last=line.get(n-1);
        int colon=-1;
        for(int i=1;i<n;i++){
            if(line.get(i).word.equals(":") && !(i+1<n && line.get(i+1).word.equals("="))){
                colon=i;break;
            }
        }
        if(HEAD.contains(head)){
            if(colon<0){
                report(last,"'"+head+"' 문장 끝에 콜론(:)을 붙여 주세요.",
                    new Edit(last.end,last.end,":","콜론(:) 추가하기"));
                pending=first;
                return;
            }
            if(colon==n-1)pending=first;
            if(ELSE.contains(head)){
                boolean ok=Set.of("만약","아니면만약","아니고만약","if","elif").contains(previous);
                if(head.equals("아니면"))ok|=LOOP.contains(previous)||previous.equals("예외")||previous.equals("except");
                if(!ok)report(first,"'"+head+"' 앞에 연결할 조건문이 없어요. '만약'과 들여쓰기가 같은지 확인하세요.");
            }
            if(IF.contains(head)){
                if(colon==1)report(first,"무엇을 비교할까요? '"+head+" 점수 >= 60:'처럼 조건을 적으세요.");
                for(int i=1;i<colon;i++){
                    Token t=line.get(i);
                    if(!t.word.equals("="))continue;
                    String left=line.get(i-1).word, right=line.get(i+1).word;
                    if(!Set.of("=","!","<",">",":").contains(left)&&!right.equals("="))
                        report(t,"조건에서 두 값이 같은지 비교할 때는 ==를 써요. =는 값을 저장할 때 사용해요.",
                            new Edit(t.start,t.end,"==","비교 기호 ==로 바꾸기"));
                }
                if(colon>1)checkEnd(line.get(colon-1));
            }else if(head.equals("반복")){
                String tail=line.get(colon-1).word;
                boolean particle=colon>=3 && line.get(1).word.matches(".+[을를]") &&
                    tail.endsWith("에서") && (colon>3||tail.length()>2);
                boolean in=false;
                for(int i=2;i<colon-1;i++)if(Set.of("안에","in").contains(line.get(i).word))in=true;
                if(!particle&&!in)report(first,"반복할 값과 범위를 확인하세요. '반복 수를 범위(5)에서:' 또는 '반복 수 안에 목록값:'처럼 적어요.");
            }else if(head.equals("함수")){
                if(colon<4||!line.get(2).word.equals("(")||!line.get(1).word.matches("[\\p{L}_][\\p{L}\\p{N}_]*"))
                    report(first,"함수 이름과 괄호가 필요해요. '함수 더하기(가, 나):'처럼 적으세요.");
            }else if(Set.of("아니면","시도","마지막에").contains(head)&&colon!=1){
                report(first,head.equals("아니면")?"'아니면:'에는 조건을 쓰지 않아요. 다른 조건은 '아니고만약'으로 시작하세요.":"'"+head+"' 뒤에는 바로 콜론(:)을 쓰세요.");
            }
            if(colon+1<n)control(line.get(colon+1),head);
        }else{
            if(ENGLISH.contains(head)&&colon==n-1)pending=first;
            control(first,"");
            if(n>1 && (head.equals("출력")||head.equals("입력")) && line.get(1).word.equals("<문자열>"))
                report(first,"'"+head+"' 뒤의 글자를 괄호로 감싸세요. "+head+"(\"안녕하세요\")처럼 적어요.");
        }
        checkEnd(last);
    }
    private void checkEnd(Token t){
        if(TRAILING.contains(t.word))report(t,"'"+t.word+"' 오른쪽에 값이나 계산식을 적어 주세요.");
    }
    private void control(Token t,String inline){
        boolean ret=t.word.equals("반환");
        if(!ret&&!t.word.equals("중단")&&!t.word.equals("건너뛰기"))return;
        if(SCOPE.contains(inline)){
            if(ret&&inline.equals("함수"))return;
        }else{
            if(!ret&&LOOP.contains(inline))return;
            for(Block b:blocks){
                if(!ret&&LOOP.contains(b.owner))return;
                if(SCOPE.contains(b.owner)){
                    if(ret&&(b.owner.equals("함수")||b.owner.equals("def")))return;
                    break;
                }
            }
        }
        report(t,ret?"'반환'은 함수 안에서 사용하세요.":"'"+t.word+"'는 '반복'이나 '동안' 안에서 사용하세요.");
    }
}
