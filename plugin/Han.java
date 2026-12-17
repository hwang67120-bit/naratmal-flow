package dev.naratmal;

import com.intellij.lang.*;
import com.intellij.lexer.*;
import com.intellij.extapi.psi.*;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.fileTypes.*;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.psi.*;
import com.intellij.psi.tree.*;
import com.intellij.codeInsight.completion.*;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.openapi.project.DumbAware;
import javax.swing.Icon;
import java.util.*;
import static com.intellij.openapi.editor.DefaultLanguageHighlighterColors.*;

public final class Han extends Language {
    public static final Han INSTANCE = new Han();
    private Han() { super("Naratmal"); }
    public String getDisplayName() { return "나랏말"; }
    public static final class FileKind extends LanguageFileType {
        public static final FileKind INSTANCE = new FileKind();
        private FileKind() { super(Han.INSTANCE); }
        public String getName() { return "Naratmal"; }
        public String getDescription() { return "나랏말 한글 코드"; }
        public String getDefaultExtension() { return "han"; }
        public Icon getIcon() { return com.intellij.icons.AllIcons.FileTypes.Text; }
    }
    static final Set<String> keywords = Set.of(("만약 아니고만약 아니면만약 아니면 반복 안에 동안 중단 건너뛰기 함수 반환 클래스 초기화 그리고 또는 부정 시도 예외 마지막에 통과 가져오기 별칭 전역 발생 이상 이하 초과 미만 같다 다르다").split(" "));
    static final Set<String> constants = Set.of("참","거짓","없음","원주율","값오류","일반오류");
    static final Set<String> tools = Set.of(("출력 입력 정수 실수 문자열 논리 길이 범위 목록 사전 집합 튜플 합계 최댓값 최솟값 절댓값 반올림 정렬 순번 묶기 역순 추가 제거 꺼내기 나누기 바꾸기 공백제거 무작위정수 고르기 제곱근").split(" "));
    static final Map<String,String> hints = Map.ofEntries(
        Map.entry("출력","화면에 보여 주기"), Map.entry("입력","글자 입력받기"),
        Map.entry("정수","정수로 바꾸기"),Map.entry("범위","시작부터 끝 직전까지"),
        Map.entry("만약","조건이 참이면 실행"),Map.entry("반복","값을 하나씩 꺼내기"),
        Map.entry("반환","함수 결과 돌려주기"),Map.entry("함수","기능 정의하기"),
        Map.entry("동안","조건이 참인 동안 반복"), Map.entry("길이","개수 세기"));
    static IElementType token(String name) {return new IElementType(name,INSTANCE);}
    static final IElementType WORD=token("WORD"), KW=token("KW"), BUILTIN=token("BUILTIN"),
        CALL=token("CALL"), CONST=token("CONST"), TEXT=token("TEXT"), NUM=token("NUM"),
        NOTE=token("NOTE"), OP=token("OP"), PAREN=token("PAREN");
    static final IFileElementType ROOT = new IFileElementType(INSTANCE);

    public static class Scan extends LexerBase {
        CharSequence src;
        int a,b,end;
        boolean closed;
        IElementType kind;
        public void start(CharSequence s,int from,int to,int state) {
            src=s;b=from;end=to;advance();
        }
        public int getState(){return 0;}
        public int getTokenStart(){return a;}
        public int getTokenEnd(){return b;}
        public IElementType getTokenType(){return kind;}
        public CharSequence getBufferSequence(){return src;}
        public int getBufferEnd(){return end;}
        char at(int i){return i<end?src.charAt(i):0;}
        public void advance(){
            a=b;
            closed=true;
            if(b>=end){kind=null;return;}
            char c=at(b++);
            if(Character.isWhitespace(c)){
                while(b<end && Character.isWhitespace(at(b))) b++;
                kind=TokenType.WHITE_SPACE;
            }else if(c=='#'){
                while(b<end && at(b)!='\n') b++;
                kind=NOTE;
            }else if(c=='\'' || c=='"'){
                closed=false;
                boolean triple=at(b)==c && at(b+1)==c;
                if(triple)b+=2;
                while(b<end){
                    char d=at(b);
                    if(!triple && d=='\n')break;
                    b++;
                    if(d=='\\' && b<end){b++;continue;}
                    if(d==c && (!triple || (at(b)==c && at(b+1)==c))){
                        if(triple)b+=2;
                        closed=true;
                        break;
                    }
                }
                kind=TEXT;
            }else if(Character.isDigit(c) || (c=='.' && Character.isDigit(at(b)))){
                while(b<end && (Character.isDigit(at(b)) || at(b)=='.' || at(b)=='_'))b++;
                kind=NUM;
            }else if(Character.isUnicodeIdentifierStart(c) || c=='_'){
                while(b<end && Character.isUnicodeIdentifierPart(at(b)))b++;
                String word=src.subSequence(a,b).toString();
                kind=keywords.contains(word)||word.equals("에서")?KW:
                    constants.contains(word)?CONST:tools.contains(word)?BUILTIN:
                    at(b)=='('?CALL:WORD;
            }else kind="()[]{}".indexOf(c)>=0?PAREN:OP;
        }
    }
    public static class Parser implements ParserDefinition {
        public Lexer createLexer(Project p){return new Scan();}
        public PsiParser createParser(Project p){
            return (root,b)->{
                var m=b.mark();
                while(!b.eof())b.advanceLexer();
                m.done(root);
                return b.getTreeBuilt();
            };
        }
        public IFileElementType getFileNodeType(){return ROOT;}
        public TokenSet getCommentTokens(){return TokenSet.create(NOTE);}
        public TokenSet getStringLiteralElements(){return TokenSet.create(TEXT);}
        public PsiElement createElement(ASTNode n){return new ASTWrapperPsiElement(n);}
        public PsiFile createFile(FileViewProvider v){
            return new PsiFileBase(v,INSTANCE){
                public FileType getFileType(){return FileKind.INSTANCE;}
            };
        }
    }
    public static class Comments implements Commenter {
        public String getLineCommentPrefix(){return "#";}
        public String getBlockCommentPrefix(){return null;}
        public String getBlockCommentSuffix(){return null;}
        public String getCommentedBlockCommentPrefix(){return null;}
        public String getCommentedBlockCommentSuffix(){return null;}
    }
    public static class Colors extends SyntaxHighlighterFactory {
        public SyntaxHighlighter getSyntaxHighlighter(Project p,VirtualFile f){
            return new SyntaxHighlighterBase(){
                public Lexer getHighlightingLexer(){return new Scan();}
                public TextAttributesKey[] getTokenHighlights(IElementType t){
                    return pack(t==KW?KEYWORD:t==NOTE?LINE_COMMENT:t==TEXT?STRING:
                        t==NUM?NUMBER:t==BUILTIN?PREDEFINED_SYMBOL:t==CALL?FUNCTION_DECLARATION:
                        t==CONST?CONSTANT:t==OP?OPERATION_SIGN:t==PAREN?PARENTHESES:null);
                }
            };
        }
    }
    public static class Complete extends CompletionContributor implements DumbAware {
        public boolean invokeAutoPopup(PsiElement pos,char c){
            return Character.isUnicodeIdentifierStart(c) || c=='_';
        }
        public void fillCompletionVariants(CompletionParameters p, CompletionResultSet result){
            var doc=p.getEditor().getDocument();
            int offset=p.getOffset(), start=offset;
            var text=doc.getImmutableCharSequence();
            while(start>0 && Character.isUnicodeIdentifierPart(text.charAt(start-1)))start--;
            var scan=new Scan();
            scan.start(text);
            Set<String> names=new LinkedHashSet<>();
            while(scan.kind!=null && scan.a<offset){
                if((scan.kind==NOTE || scan.kind==TEXT) && scan.b>=offset){
                    result.stopHere();return;
                }
                if((scan.kind==WORD || scan.kind==CALL) && scan.b<=start)
                    names.add(scan.getTokenText());
                scan.advance();
            }
            var out=result.withPrefixMatcher(text.subSequence(start,offset).toString());
            Set<String> words=new LinkedHashSet<>();
            words.addAll(keywords);words.addAll(tools);words.addAll(constants);words.addAll(names);
            words.add("에서");
            for(String word:words){
                boolean call=tools.contains(word);
                String hint=hints.getOrDefault(word,call?"기본 함수":constants.contains(word)?"기본값":names.contains(word)?"내 이름":"문법");
                var item=LookupElementBuilder.create(word).withTypeText(hint,true);
                if(call)item=item.withTailText("()",true).withInsertHandler((ctx,ignored)->{
                    int end=ctx.getTailOffset();
                    var d=ctx.getDocument();
                    if(end==d.getTextLength() || d.getCharsSequence().charAt(end)!='(')
                        d.insertString(end,"()");
                    ctx.getEditor().getCaretModel().moveToOffset(end+1);
                    if(ctx.getCompletionChar()=='(')ctx.setAddCompletionChar(false);
                });
                out.addElement(item);
            }
            result.stopHere();
        }
    }
}
