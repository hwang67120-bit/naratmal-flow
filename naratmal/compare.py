"""Read a .han buffer as data. Compile for syntax checks only, never run it."""
import ast
import base64
import sys
import tokenize
from dataclasses import dataclass

from 나랏말 import 변환, 문법수정, 안내, 도구

NAMES = {k: v.__name__ for k, v in 도구.items() if callable(v)}
NAMES.update(출력="print", 추가="list.append", 제거="list.remove", 꺼내기="list.pop",
             나누기="str.split", 바꾸기="str.replace", 공백제거="str.strip",
             무작위정수="random.randint", 고르기="random.choice", 제곱근="math.sqrt",
             원주율="math.pi")
NOTES = {"if": "조건이 참이면 다음 블록 실행", "else": "앞 조건에 해당하지 않을 때 실행",
         "elif": "앞 조건이 거짓이면 다음 조건 확인", "def": "함수 정의", "return": "결과 돌려주기",
         "for": "값을 하나씩 꺼내 반복", "while": "조건이 참인 동안 반복",
         "in": "대상에서 값을 꺼내거나 포함 여부 확인", "print": "화면에 표시",
         "input": "글자 입력받기", "range": "끝값 직전까지의 범위", "len": "개수 구하기",
         "sum": "합계 계산", "int": "정수로 변환", "str": "문자열로 변환",
         "break": "반복 끝내기", "continue": "다음 반복으로 이동", "==": "두 값이 같은지 비교",
         "and": "두 조건이 모두 참", "or": "하나 이상이 참", "not": "참과 거짓 뒤집기"}


@dataclass
class Comparison:
    code: str
    header: str
    notes: list[str]


def compare(source):
    translated = 변환(source)
    tree = ast.parse(translated, filename="<나랏말>")
    compile(tree, "<나랏말>", "exec")
    lines = translated.split("\n")
    original = source.split("\n")
    notes = [[] for _ in lines]
    imports = set()
    changes = {}
    bound = set()

    def explain(line, old, new):
        item = f"{old} → {new}"
        if new in NOTES:
            item += "  ·  " + NOTES[new]
        if item not in notes[line-1]:
            notes[line-1].append(item)

    for line, start, end, word in 문법수정(source):
        if word:
            explain(line, original[line-1][start:end], word.strip())
        else:
            notes[line-1].append("‘에서’는 반복 변수 뒤의 in으로 표현해요.")

    for node in ast.walk(tree):
        if isinstance(node, ast.Name) and not isinstance(node.ctx, ast.Load):
            bound.add(node.id)
        elif isinstance(node, ast.arg):
            bound.add(node.arg)
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            bound.add(node.name)
        elif isinstance(node, ast.alias):
            bound.add(node.asname or node.name.split(".")[0])
        elif isinstance(node, (ast.ExceptHandler, ast.MatchAs, ast.MatchStar)) and node.name:
            bound.add(node.name)

    def replace(node, name, target):
        # AST columns are byte offsets in UTF-8, unlike tokenize's character offsets.
        row = node.lineno - 1
        start = node.col_offset
        raw = lines[row].encode()
        if not raw.startswith(name.encode(), start):
            return
        changes.setdefault(row, []).append((start, start+len(name.encode()), target))
        explain(node.lineno, name, target)

    for node in ast.walk(tree):
        if isinstance(node, ast.Name) and node.id in NAMES:
            target = NAMES[node.id]
            root = target.split(".")[0]
            if node.id in bound or root in bound:
                notes[node.lineno-1].append(f"‘{node.id}’ 또는 ‘{root}’ 이름이 재정의되어 원문을 유지했어요.")
                continue
            if root in ("random", "math"):
                imports.add("import " + root)
            replace(node, node.id, target)
        elif isinstance(node, ast.Call) and isinstance(node.func, ast.Name) and node.func.id == "출력":
            if "출력" not in bound and "print" not in bound:
                for kw in node.keywords:
                    if kw.arg in ("끝", "구분"):
                        replace(kw, kw.arg, {"끝":"end", "구분":"sep"}[kw.arg])

    for row, edits in changes.items():
        raw = lines[row].encode()
        for start, end, word in sorted(edits, reverse=True):
            raw = raw[:start] + word.encode() + raw[end:]
        lines[row] = raw.decode()
    code = "\n".join(lines)
    header = "\n".join(sorted(imports))
    compile(code, "<파이썬 비교>", "exec")
    return Comparison(code, header, ["\n".join(items) for items in notes])


def encode(s):
    return base64.b64encode(s.encode()).decode("ascii")


def main():
    source = sys.stdin.buffer.read().decode("utf-8")
    try:
        result = compare(source)
    except (SyntaxError, tokenize.TokenError, ValueError, RecursionError) as exc:
        line = exc.args[1][0] if isinstance(exc, tokenize.TokenError) else getattr(exc, "lineno", None)
        line = max(1, min(line or 1, source.count("\n")+1))
        print("ERR", line, encode(안내(exc, {})), sep="\t")
        return
    print("OK", encode(result.header), sep="\t")
    for line, note in zip(result.code.split("\n"), result.notes, strict=True):
        print(encode(line), encode(note), sep="\t")


if __name__ == "__main__":
    main()
