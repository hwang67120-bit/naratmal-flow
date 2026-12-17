"""Bounded expression checks for generated exercises. No execution of student code."""
import ast
import base64
import math
import operator
import re
import sys
import tokenize
from dataclasses import dataclass
from 나랏말 import 변환, 안내, 표시
from .parts import practice_tree, LayoutError

SLOT = re.compile(r"빈칸_([1-9]\d*)$")
OPS = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul,
       ast.Div: operator.truediv, ast.FloorDiv: operator.floordiv, ast.Mod: operator.mod,
       ast.Eq: operator.eq, ast.NotEq: operator.ne, ast.Lt: operator.lt,
       ast.LtE: operator.le, ast.Gt: operator.gt, ast.GtE: operator.ge}


class Manual(Exception):
    pass


def number(x):
    if type(x) not in (int, float):
        raise TypeError
    if not -1e100 <= x <= 1e100:
        raise Manual
    return x


def value(node, env):
    """Only pure, small numeric operations and literal data are supported."""
    match node:
        case ast.Constant(value=x):
            if isinstance(x, (str, bool)):
                return x
            return number(x)
        case ast.Name(id=name):
            if name not in env:
                raise NameError(name)
            return env[name]
        case ast.List(elts=items) | ast.Tuple(elts=items):
            return [value(item, env) for item in items]
        case ast.UnaryOp(op=op, operand=item):
            x = value(item, env)
            if isinstance(op, ast.Not):
                return not x
            if isinstance(op, (ast.UAdd, ast.USub)):
                return -number(x) if isinstance(op, ast.USub) else number(x)
        case ast.BinOp(left=a, op=op, right=b) if type(op) in OPS:
            return number(OPS[type(op)](number(value(a, env)), number(value(b, env))))
        case ast.BoolOp(op=op, values=items):
            for item in items:
                x = value(item, env)
                if bool(x) == isinstance(op, ast.Or):
                    break
            return x
        case ast.Compare(left=a, ops=ops, comparators=items):
            left = value(a, env)
            for op, item in zip(ops, items):
                if type(op) not in OPS:
                    raise Manual
                right = value(item, env)
                if not OPS[type(op)](left, right):
                    return False
                left = right
            return True
        case ast.IfExp(test=test, body=yes, orelse=no):
            return value(yes if value(test, env) else no, env)
        case ast.Call(func=ast.Name(id=name), args=[item], keywords=[]) if name in ("합계", "길이", "절댓값"):
            x = value(item, env)
            if name == "길이":
                return len(x)
            if name == "절댓값":
                return abs(number(x))
            return number(sum(number(i) for i in x))
        case ast.Subscript(value=seq, slice=index):
            return value(seq, env)[value(index, env)]
    raise Manual


@dataclass
class Result:
    slot: int
    line: int
    status: str
    note: str


def compare_expr(expr, cases, hint):
    for env, expected in cases:
        context = ", ".join(f"{k}={표시(v)}" for k, v in env.items())
        try:
            actual = value(expr, env)
        except ZeroDivisionError:
            return "수정", f"{context}일 때 0으로 나누게 돼요. {hint}"
        except IndexError:
            return "수정", f"{context}일 때 목록 범위를 벗어났어요. {hint}"
        if type(expected) is bool:
            correct = actual is expected
        else:
            correct = type(actual) in (int, float) and math.isclose(actual, expected, rel_tol=1e-10, abs_tol=1e-9)
        if not correct:
            return "수정", f"{context} → 예상 {표시(expected)}, 작성한 식 {str(표시(actual))[:60]}. {hint}"
    return "통과", f"예시 {len(cases)}개에서 예상한 결과가 나왔어요."


def input_check(name, expr):
    x = value(expr, {})
    if name == "회원여부":
        valid, hint = type(x) is bool, "참 또는 거짓을 따옴표 없이 적으세요."
    elif name == "점수들":
        valid = isinstance(x, list) and all(type(v) in (int, float) for v in x)
        hint = "숫자를 담은 목록을 넣으세요. 빈 목록도 시험할 수 있어요."
    elif name == "상품들":
        valid = isinstance(x, list) and all(isinstance(p, list) and len(p) == 2 and
            all(type(v) in (int, float) for v in p) for p in x)
        hint = "단가와 수량을 쌍으로 묶은 목록이 필요해요."
    elif name.startswith("입력값"):
        return "직접 확인", "입력값의 종류가 시나리오에 맞는지 확인하세요."
    else:
        valid, hint = type(x) in (int, float), "계산할 숫자를 따옴표 없이 적으세요."
        if name == "출석률":
            valid, hint = valid and 0 <= x <= 100, "출석률은 0부터 100 사이의 숫자로 적으세요."
    return ("형식 확인", "예시 입력의 자료형이 맞아요.") if valid else ("수정", hint)


def order_cases(template, final):
    """Use the original rate, membership and shipping rules, not earlier student answers."""
    code = "\n".join(s.split("#", 1)[0].strip() for s in template)
    rate = re.search(r"^할인액 = 빈칸_\d+ \* ([\d.]+) / 100$", code, re.M)
    fixed = re.findall(r"^할인액 = (\d+)$", code, re.M)
    discounted = "할인후금액 =" in code
    membership = "만약 회원여부:" in code
    shipping = "배송비 =" in code
    threshold = re.search(r"^만약 (주문금액|할인후금액) (>=|<=|>|<) (-?\d+(?:\.\d+)?):$", code, re.M)
    fees = re.findall(r"^배송비 = (\d+)$", code, re.M)
    compare = {">=": operator.ge, "<=": operator.le, ">": operator.gt, "<": operator.lt}
    prices = [40000, 10000, 32500, 9900]
    if threshold and final:
        limit = float(threshold[3])
        prices.extend([max(0, limit-1), limit, limit+1])
    cases = []
    for price in prices:
        for member in ([True, False] if membership else [True]):
            env = {"주문금액": price}
            if membership:
                env["회원여부"] = member
            total = price
            if discounted:
                if rate:
                    discount = price * float(rate[1]) / 100
                elif fixed and (len(fixed) > 1 or not membership):
                    discount = int(fixed[-1])
                else:
                    # An unresolved discount can still be used as an intermediate value.
                    discount = 1500 if price > 10000 else 0
                env["할인액"] = discount if member else 0
                total -= env["할인액"]
                if final:
                    env["할인후금액"] = total
            if shipping and final:
                fee = int(fees[-1]) if fees and (len(fees) > 1 or not threshold) else 3000
                if threshold and compare[threshold[2]](env[threshold[1]], float(threshold[3])):
                    fee = 0
                elif not threshold and not fees:
                    fee = 2500 if price > 10000 else 0
                env["배송비"] = fee
                total += fee
            cases.append((env, total))
    return cases


def check(name, expr, original, template, line):
    if sum(1 for _ in ast.walk(expr)) > 160:
        raise Manual
    if line < next(i for i, s in enumerate(template) if s.startswith("# 2. 처리")):
        return input_check(name, expr)
    stock = any("주문수량이 양수이고" in s for s in template)
    if name == "평균":
        return compare_expr(expr, [({"점수들": xs}, sum(xs)/len(xs)) for xs in
            ([50, 71], [45], [10, 20, 60], [0, 0, 0, 1])], "합계를 실제 점수 개수로 나누세요. 소수점도 확인해 보세요.")
    if name == "주문금액":
        return compare_expr(expr, [({"단가": a, "수량": b}, a*b) for a, b in
            ((1200, 3), (500, 1), (2300, 0))], "단가와 개수로 한 항목의 금액을 구하세요.")
    if name == "할인액" and isinstance(original, ast.BinOp):
        rate = original.left.right.value
        return compare_expr(expr, [({"주문금액": x}, x*rate/100) for x in
            (10000, 32100, 0, 999)], f"주문금액에 {rate}%를 적용해요. 두 번 할인하지 않았는지 보세요.")
    if name == "할인후금액":
        return compare_expr(expr, order_cases(template, False), "할인액만큼 원래 가격이 줄어야 해요.")
    if name == "최종결제금액":
        if any(word in "\n".join(template) for word in ("쿠폰", "포인트", "수수료", "부가세", "세금", "환불", "내 답변 — 결제")):
            raise Manual
        return compare_expr(expr, order_cases(template, True), "할인과 배송비 중 적용되는 항목을 각각 한 번만 반영하세요.")
    if stock and name == "만약":
        return compare_expr(expr, [({"재고": a, "주문수량": b}, 0 < b <= a) for a, b in
            ((5, 5), (5, 6), (5, 0), (0, 1), (4, 2), (3, -1))], "재고와 같은 주문은 가능해요. 0개와 초과 주문은 제외하세요.")
    if stock and name == "결과" and "차감 후" in template[line]:
        return compare_expr(expr, [({"재고": a, "주문수량": b}, a-b) for a, b in
            ((5, 2), (4, 4), (12, 1))], "남은 수량은 주문한 만큼 줄어들어요.")
    if name == "결과" and not stock:
        x = value(expr, {})
        if not isinstance(x, str) or not x.strip():
            return "수정", "보여 줄 문구를 따옴표 안에 적어 보세요."
        positive = "합격일 때" in template[line]
        negative = "충족하지 못할" in template[line]
        if (positive and x.strip() == "불합격") or (negative and x.strip() == "합격"):
            return "수정", "합격과 불합격 문구가 반대로 들어갔는지 확인하세요."
        return "형식 확인", "문자열이에요. 이 경우에 어울리는 안내인지 읽어 보세요."
    raise Manual


def grade(template, source):
    if max(len(template), len(source)) > 60000:
        return [Result(0, 1, "직접 확인", "6만 자 이하의 연습 파일을 사용하세요.")]
    lines = template.splitlines()
    try:
        before, after = ast.parse(변환(template)), practice_tree(source)
    except LayoutError as err:
        return [Result(0, err.line, "직접 확인", str(err))]
    except (SyntaxError, tokenize.TokenError, ValueError, RecursionError) as err:
        line = getattr(err, "lineno", None) or 1
        return [Result(0, line, "문법", 안내(err, {}))]
    results = []

    def visit(a, b):
        if isinstance(a, ast.stmt):
            field = "test" if isinstance(a, ast.If) else "value"
            original = getattr(a, field, None)
            if original is not None:
                slots = [m for n in ast.walk(original) if isinstance(n, ast.Name) and (m := SLOT.fullmatch(n.id))]
                if slots:
                    if type(a) != type(b):
                        raise Manual
                    if isinstance(a, (ast.Assign, ast.AugAssign)):
                        target = a.targets[0] if isinstance(a, ast.Assign) else a.target
                        name = target.id
                    else:
                        name = "만약" if field == "test" else "동작"
                    for key in a._fields:
                        if key != field:
                            visit(getattr(a, key), getattr(b, key))
                    expr = getattr(b, field)
                    if any(isinstance(n, ast.Name) and SLOT.fullmatch(n.id) for n in ast.walk(expr)):
                        status, note = "빈칸", "아직 답을 채우지 않았어요."
                    else:
                        try:
                            status, note = check(name, expr, original, lines, a.lineno-1)
                        except (Manual, RecursionError):
                            status, note = "직접 확인", "자동 판정 범위 밖이에요. 구현 순서와 실제 결과를 비교하세요."
                        except NameError as err:
                            status, note = "직접 확인", f"‘{str(err)[:40]}’의 값을 확인할 수 없어요. 변수 이름과 따옴표를 살펴보세요."
                        except (ArithmeticError, TypeError, IndexError):
                            status, note = "수정", "계산에 쓰인 자료형, 나누는 값과 목록 범위를 확인하세요."
                    results.append(Result(int(slots[0][1]), expr.lineno, status, note))
                    return
        if type(a) != type(b):
            raise Manual
        if isinstance(a, ast.AST):
            for key in a._fields:
                visit(getattr(a, key), getattr(b, key))
        elif isinstance(a, list):
            if len(a) != len(b):
                raise Manual
            for x, y in zip(a, b):
                visit(x, y)
        elif a != b:
            raise Manual

    try:
        visit(before, after)
    except (Manual, RecursionError):
        return [Result(0, 1, "직접 확인", "빈칸 밖의 코드 구조가 달라졌어요. 원래 뼈대의 변수와 조건을 확인하세요.")]
    return sorted(results, key=lambda r: r.slot)


if __name__ == "__main__":
    template, source = (base64.b64decode(sys.stdin.buffer.readline()).decode() for _ in range(2))
    for r in grade(template, source):
        print(r.slot, r.line, r.status, base64.b64encode(r.note.encode()).decode(), sep="\t")
