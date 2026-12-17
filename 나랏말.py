"""한글 소스의 토큰을 변환하여 CPython으로 실행한다."""
import difflib
import io
import math
import random
import reprlib
import sys
import tokenize as t
from pathlib import Path

켜기, 끄기 = True, False

문법 = dict(만약='if', 아니고만약='elif', 아니면만약='elif', 아니면='else',
          반복='for', 안에='in', 동안='while', 중단='break', 건너뛰기='continue',
          함수='def', 반환='return', 클래스='class', 초기화='__init__',
          참='True', 거짓='False', 없음='None', 그리고='and', 또는='or', 부정='not',
          시도='try', 예외='except', 마지막에='finally', 통과='pass',
          가져오기='import', 별칭='as', 전역='global', 발생='raise',
          이상='>=', 이하='<=', 초과='>', 미만='<', 같다='==', 다르다='!=')

def 표시(값):
    if 값 is True:
        return '참'
    if 값 is False:
        return '거짓'
    if 값 is None:
        return '없음'
    return 값

def 출력(*값들, 구분=' ', 끝='\n'):
    print(*map(표시, 값들), sep=구분, end=끝)

도구 = dict(출력=출력, 입력=input, 정수=int, 실수=float, 문자열=str, 논리=bool,
          길이=len, 범위=range, 목록=list, 사전=dict, 집합=set, 튜플=tuple,
          합계=sum, 최댓값=max, 최솟값=min, 절댓값=abs, 반올림=round,
          정렬=sorted, 순번=enumerate, 묶기=zip, 역순=reversed,
          추가=list.append, 제거=list.remove, 꺼내기=list.pop,
          나누기=str.split, 바꾸기=str.replace, 공백제거=str.strip,
          무작위정수=random.randint, 고르기=random.choice, 제곱근=math.sqrt,
          원주율=math.pi, 값오류=ValueError, 일반오류=Exception)

def 문법수정(원문):
    수정 = []
    문장 = []
    for 토큰 in t.generate_tokens(io.StringIO(원문).readline):
        종류, 말, (줄, 시작), (_, 끝), _ = 토큰
        if 종류 == t.NEWLINE:
            문장 = []
        if 종류 in (t.NL, t.NEWLINE, t.INDENT, t.DEDENT, t.COMMENT, t.ENDMARKER):
            continue
        문장.append(토큰)
        if 종류 == t.NAME and 말 in 문법:
            수정.append((줄, 시작, 끝, 문법[말]))
        if 말 == ':' and len(문장) >= 4 and 문장[0].string == '반복':
            변수, 꼬리 = 문장[1], 문장[-2]
            if (변수.type == t.NAME and 변수.string.endswith(('을', '를'))
                    and len(변수.string) > 1 and 문장[2].string not in ('안에', 'in')
                    and 꼬리.type == t.NAME and 꼬리.string.endswith('에서')):
                수정.append((변수.start[0], 변수.end[1]-1, 변수.end[1], ' in'))
                수정.append((꼬리.start[0], 꼬리.end[1]-2, 꼬리.end[1], ''))
    return 수정

def 변환(원문):
    """줄 수와 공백을 유지하고 문자열과 주석의 내용은 보존한다."""
    줄들 = 원문.splitlines(keepends=True)
    for 줄, 시작, 끝, 새말 in sorted(문법수정(원문), reverse=True):
        기존 = 줄들[줄-1]
        줄들[줄-1] = 기존[:시작] + 새말 + 기존[끝:]
    return ''.join(줄들)

def 안내(오류, 환경):
    if isinstance(오류, IndentationError):
        return '들여쓰기를 확인하세요. 같은 단계는 같은 칸에 맞추고, 한 단계 안쪽은 공백 4칸을 더 넣어요.'
    if isinstance(오류, (SyntaxError, t.TokenError)):
        설명 = str(오류)
        if "expected ':'" in 설명:
            return '이 줄 끝에 콜론(:)을 붙여 주세요.'
        if any(말 in 설명 for 말 in ('closed', 'EOF', 'string', 'bracket', 'unmatched')):
            return '따옴표 또는 괄호가 짝을 이루는지 확인하세요.'
        return '문법을 확인하세요. 만약 조건: 또는 반복 수를 범위(5)에서: 처럼 적어요.'
    if isinstance(오류, NameError) and 오류.name:
        후보 = difflib.get_close_matches(오류.name, 환경, 1, cutoff=0.55)
        return f"'{오류.name}'에 아직 값이 없어요." + (f" 혹시 '{후보[0]}'인가요?" if 후보 else '')
    if isinstance(오류, ZeroDivisionError):
        return '0으로 나눌 수 없어요. 나누는 수를 확인하세요.'
    if isinstance(오류, IndexError):
        return '해당 순서에 값이 없어요. 첫 번째 값의 번호는 0이에요.'
    if isinstance(오류, KeyError):
        return f'사전에 {오류} 항목이 없어요.'
    if isinstance(오류, ValueError):
        return f'값의 형식을 확인하세요. 정수 변환에는 "12"처럼 숫자를 넣어요. ({오류})'
    if isinstance(오류, TypeError):
        return f'값의 종류나 함수에 전달한 값의 개수를 확인하세요. ({오류})'
    if isinstance(오류, EOFError):
        return '입력할 값이 없어요. 실행 창에 값을 적고 엔터를 누르세요.'
    return f'실행 중 문제가 생겼어요. {오류}'

class 나랏말오류(Exception):
    """프로그램에서 한글 코드의 오류를 받아 처리할 때 사용한다."""

def 실행(원문, 흐름=False, *, 파일=None, 시작줄=None, 오류전달=False, 관찰자=None):
    호출 = sys._getframe(1)
    파일 = str(파일 or 호출.f_code.co_filename)
    if 시작줄 is None:
        시작줄 = 호출.f_lineno
    del 호출
    이름 = '<나랏말 ' + 파일 + '>'
    줄들 = 원문.splitlines()
    환경 = dict(도구, __name__='__main__', __file__=파일)
    이전 = sys.gettrace()
    기록 = {}
    횟수 = 0

    def 추적(틀, 사건, 값):
        nonlocal 횟수
        if 틀.f_code.co_filename != 이름 or 횟수 >= 300:
            return None
        if 사건 == 'call' and 틀.f_code.co_name != '<module>':
            print(f'      ↳ {틀.f_code.co_name} 함수로 이동')
        if 사건 in ('line', 'return'):
            상태 = {키: reprlib.repr(표시(내용)) if not isinstance(내용, (bool,type(None))) else 표시(내용)
                  for 키, 내용 in 틀.f_locals.items()
                  if not 키.startswith('__') and (키 not in 도구 or 내용 is not 도구[키]) and
                  type(내용) in (str, int, float, bool, list, tuple, dict, set, type(None))}
            전 = 기록.get(틀, {})
            for 키, 내용 in 상태.items():
                if 전.get(키) != 내용:
                    print(f'      → {키} = {내용}')
            if 사건 == 'return':
                if 틀.f_code.co_name != '<module>' and 값 is not None:
                    print(f'      ↰ {틀.f_code.co_name} 결과 = {reprlib.repr(값)}')
                기록.pop(틀, None)
            else:
                기록[틀] = 상태
                번호 = 틀.f_lineno
                print(f'[{번호+시작줄-1}줄] {줄들[번호-1].strip()}')
                횟수 += 1
                if 횟수 == 300:
                    print('흐름 안내는 300단계까지만 보여 드려요. 실행은 계속됩니다.')
        return 추적

    try:
        번역 = 변환(원문)
        코드 = compile(번역, 이름, 'exec')
        if 관찰자 is not None:
            sys.settrace(관찰자.prepare(번역, 이름))
        elif 흐름:
            sys.settrace(추적)
        try:
            exec(코드, 환경)
        finally:
            if 흐름 or 관찰자 is not None:
                sys.settrace(이전)
    except Exception as 오류:
        번호 = getattr(오류, 'lineno', None)
        if isinstance(오류, t.TokenError):
            번호 = 오류.args[1][0]
        위치 = 오류.__traceback__
        while 위치:
            if 위치.tb_frame.f_code.co_filename == 이름:
                번호 = 위치.tb_lineno
                환경.update(위치.tb_frame.f_locals)
            위치 = 위치.tb_next
        번호 = max(1, min(번호 or 1, len(줄들)))
        보고 = [f'{Path(파일).name} {번호+시작줄-1}줄에서 멈췄어요.']
        if 줄들:
            보고.append('    ' + 줄들[번호-1].strip())
        보고.append(안내(오류, 환경))
        if 오류전달:
            raise 나랏말오류('\n'.join(보고)) from 오류
        print('\n'.join(보고), file=sys.stderr)
        raise SystemExit(1) from None
    finally:
        기록.clear()
    return 환경

if __name__ == '__main__':
    경로 = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name('내코드.han')
    실행(경로.read_text(encoding='utf-8-sig'), '--흐름' in sys.argv, 파일=경로, 시작줄=1)
