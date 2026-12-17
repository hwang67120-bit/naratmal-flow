package dev.naratmal;

import java.nio.file.*;
import java.util.List;

public class SyntaxCheckTest {
    static int valid,invalid,repairs;
    static List<SyntaxCheck.Problem> inspect(String s){
        var problems=SyntaxCheck.inspect(s,()->{});
        for(var p:problems)if(p.from()<0||p.from()>=p.to()||p.to()>s.length())
            throw new AssertionError("range "+p);
        return problems;
    }
    static void good(String s){
        var bad=inspect(s);
        if(!bad.isEmpty())throw new AssertionError("false positive "+s+" "+bad);
        valid++;
    }
    static void bad(String s,String hint){
        if(inspect(s).stream().noneMatch(p->p.message().contains(hint)))
            throw new AssertionError("missing "+hint+" for "+s+" "+inspect(s));
        invalid++;
    }
    static void repair(String s,String expected){
        var issues=inspect(s);
        if(issues.size()!=1||issues.get(0).edit()==null)throw new AssertionError(issues);
        String fixed=issues.get(0).edit().apply(s);
        if(!fixed.equals(expected))throw new AssertionError(fixed);
        good(fixed);
        repairs++;
    }
    public static void main(String[] args)throws Exception{
        good("");good("# 만약 잘못 = 4 )");
        good("출력(\"# 만약 ( ]\", 끝=\"!\")");
        good("출력('그가 \\'안녕\\'이라고 말했다')");
        good("글 = '''만약\\n ( \\n )\\n'''".replace("\\n","\n"));
        good("만약 함수값(값=2) == 참:\n    # 설명\n    출력(1)\n아니고만약 값 != 2:\n    통과\n아니면:\n    통과");
        good("만약 (값 >= 3 그리고\n    값 <= 7):\n    출력(값)");
        good("함수 인사(이름='친구'):\n    반환 이름");
        good("함수 계산(값): 반환 값+1");
        good("반복 수를 값들에서:\n    만약 수 == 2: 중단\n아니면:\n    출력(0)");
        good("반복 수 안에 [1, 2, 3]:\n    건너뛰기");
        good("목록값 = [\n  1,\n     2,\n]\n출력(목록값)");
        good("값 = 3 + \\\n    5");
        good("만약 참:\n\t출력('🐾')\n\t출력(2)");
        good("값 = {'이름': '철수'}\n출력(값['이름'])");
        good("시도:\n    출력(1)\n예외 값오류:\n    통과\n마지막에:\n    출력('끝')");
        good("만약 참:\n    만약 거짓:\n        통과\n    아니면:\n        통과\n아니면:\n    통과");
        good("만약 값 이상 3:\r\n    출력(값)\r\n");
        repair("만약 참  # 🐾\n    출력(1)","만약 참:  # 🐾\n    출력(1)");
        repair("출력('😀')\n만약 점수 = 60:\n    통과","출력('😀')\n만약 점수 == 60:\n    통과");
        repair("출력([1,2))","출력([1,2])");
        bad("만약 참:\n출력(1)","공백");
        bad("만약 참:\n    # 아직","들여쓴");
        bad("    출력(1)","예상하지");
        bad("만약 참:\n    출력(1)\n  출력(2)","위치");
        bad("출력('안녕)","따옴표");
        bad("문장 = '''끝","따옴표");
        bad("출력(값","닫는");
        bad("값 = 2]","짝");
        bad("함수 더하기:\n    통과","괄호");
        bad("반복 수 범위(3):\n    통과","반복할");
        bad("아니면:\n    통과","연결");
        bad("만약 :\n    통과","비교");
        bad("값 =","오른쪽");
        bad("만약 점수 >= :\n    통과","오른쪽");
        bad("반환 3","함수 안");
        bad("중단","반복");
        bad("동안 참:\n    함수 별도():\n        건너뛰기","반복");
        bad("출력 \"반가워요\"","괄호");
        bad("반복 수를 에서:\n    통과","반복할");
        int prefixes=0;
        for(String arg:args){
            String text=Files.readString(Path.of(arg));
            good(text);
            for(int i=0;i<text.length();i++){inspect(text.substring(0,i));prefixes++;}
        }
        if(inspect("값 =\n".repeat(500)).size()!=80)throw new AssertionError("diagnostic cap");
        System.out.println("prefixes="+prefixes);
        System.out.printf("valid=%d invalid=%d repaired=%d%n",valid,invalid,repairs);
    }
}
