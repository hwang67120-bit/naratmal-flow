"""나랏말 실행기와 연습 파일 생성기."""
import argparse
from pathlib import Path
from importlib.resources import files
from 나랏말 import 실행, 변환, 켜기, 끄기

종류들 = ('조건', '합산', '변환')

def 연습(종류='조건', 목표=''):
    if 종류 not in 종류들:
        raise ValueError('조건, 합산, 변환 중 하나를 고르세요.')
    예시 = files(__package__).joinpath(종류 + '.han').read_text(encoding='utf-8')
    목표 = ' '.join(목표.splitlines()).strip()
    머리 = '# 내 목표 — ' + 목표 + '\n' if 목표 else ''
    return 머리 + "from 나랏말 import 실행, 켜기\n\n실행(r'''\n" + 예시.rstrip() + "\n''', 흐름=켜기)\n"

def main():
    설명 = argparse.ArgumentParser(prog='han', description='나랏말로 기능 하나를 연습합니다.')
    명령 = 설명.add_subparsers(dest='명령', required=True)
    새로 = 명령.add_parser('시작', help='실행 가능한 파이썬 연습 파일 만들기')
    새로.add_argument('종류', choices=종류들, nargs='?', default='조건')
    새로.add_argument('파일', nargs='?', default='첫기능.py')
    새로.add_argument('--목표', default='')
    돌리기 = 명령.add_parser('실행', help='한글 소스(.han) 실행하기')
    돌리기.add_argument('파일')
    보기 = 돌리기.add_mutually_exclusive_group()
    보기.add_argument('--흐름', action='store_true')
    보기.add_argument('--흐름도', action='store_true', help='실제 실행 경로를 단계별로 표시하기')
    설정 = 설명.parse_args()
    경로 = Path(설정.파일)
    try:
        if 설정.명령 == '시작':
            if 경로.suffix != '.py':
                설명.error('연습 파일 이름 끝에 .py를 붙여 주세요.')
            내용 = 연습(설정.종류, 설정.목표)
            with 경로.open('x', encoding='utf-8') as 파일:
                파일.write(내용)
            print(f'{경로} 파일을 만들었어요. PyCharm에서 열고 실행하세요.')
        else:
            if 경로.suffix != '.han':
                설명.error('한글 소스는 .han 파일을 선택하세요. .py 파일은 PyCharm으로 실행하세요.')
            원문 = 경로.read_text(encoding='utf-8-sig')
            if 설정.흐름도:
                from .diagram import show
                show(원문, 경로)
            else:
                실행(원문, 설정.흐름, 파일=경로, 시작줄=1)
    except FileExistsError:
        설명.error('같은 이름의 파일이 있어요. 다른 이름을 골라 주세요.')
    except (OSError, UnicodeError) as 오류:
        설명.error(f'파일을 처리할 수 없어요. {오류}')
