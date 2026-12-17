"""Generate examples from a resolved plan and trace a small, side-effect-free Han subset."""
import ast
import base64
import math
import re
import sys
import tokenize
from dataclasses import dataclass
from itertools import product
from 나랏말 import 변환, 안내, 표시
from .grade import Manual, SLOT, value
from .parts import practice_tree, LayoutError
from .review import comparisons, names, nodes, literal, Finding


@dataclass
class Case:
    kind: str
    inputs: dict
    expected: object
    hint: str
    manual: bool = False

    def describe(self):
        return ", ".join(f"{key}={표시(v)}" for key, v in self.inputs.items())


def around(n):
    delta = 1 if isinstance(n, int) else 10 ** -min(6, len(str(n).partition(".")[2]))
    return [round(n-delta, 8), n, round(n+delta, 8)]


def exam_cases(tree, goal, inputs):
    average = "점수들" in inputs
    subject = "평균" if average else "점수"
    test = next((n.test for n in nodes(tree, ast.If) if subject in names(n.test)), None)
    if test is None:
        return
    limits = {left.id: amount for left, _, amount, _ in comparisons(test) if isinstance(left, ast.Name)}
    if subject not in limits or "출석률" in inputs and "출석률" not in limits:
        return
    cutoff = limits[subject]
    rates = around(limits["출석률"]) if "출석률" in limits else [None]
    fail = "재시험" if "재시험" in goal else "불합격"
    for score, rate in product(around(cutoff), rates):
        data = {"점수들": [score-1, score+1]} if average else {"점수": score}
        if rate is not None:
            if not 0 <= rate <= 100:
                continue
            data["출석률"] = rate
        result = value(test, {subject: score, "출석률": rate})
        yield Case("경계", data, "합격" if result else fail,
                   "기준과 같은 점수의 처리와 조건의 연결 방식을 확인하세요.")
    if average:
        other = {"출석률": rates[1]} if "출석률" in limits else {}
        data = {"점수들": [cutoff-10, cutoff+2, cutoff+2], **other}
        result = value(test, {subject: cutoff-2, **other})
        yield Case("일반", data, "합격" if result else fail, "점수 개수가 달라져도 평균이 맞는지 확인하세요.")
        yield Case("예외", {"점수들": [], **other}, "빈 목록 안내", "점수가 없을 때는 나누기 전에 처리하세요.", True)
    else:
        other = {"출석률": rates[1]} if "출석률" in limits else {}
        score = cutoff+5
        yield Case("일반", {"점수": score, **other}, "합격" if value(test, {"점수": score, **other}) else fail,
                   "점수 기준과 각 경우에 출력할 문구를 확인하세요.")


def checkout_cases(tree, inputs):
    # Read only the generated reference. A student's changed threshold must not alter the oracle.
    assigns = {}
    for n in nodes(tree, ast.Assign):
        if isinstance(n.targets[0], ast.Name):
            assigns.setdefault(n.targets[0].id, []).append(n.value)
    member = "회원여부" in inputs
    fraction, fixed = 0, 0
    if "할인액" in assigns:
        discount = assigns["할인액"][-1]
        if isinstance(discount, ast.BinOp) and isinstance(discount.left, ast.BinOp):
            fraction = literal(discount.left.right) / 100
        elif literal(discount) is not None:
            fixed = literal(discount)
        else:
            return
        if any(names(i.test) != {"회원여부"} for i in nodes(tree, ast.If)
               if any(isinstance(a, ast.Assign) and "할인액" in names(a.targets[0]) for a in i.body)):
            return
    fees = [literal(x) for x in assigns.get("배송비", [])]
    shipping = next((i for i in nodes(tree, ast.If) if any(isinstance(a, ast.Assign)
                    and "배송비" in names(a.targets[0]) for a in i.body)), None)
    if "배송비" not in inputs and None in fees:
        return
    limit = None
    if shipping:
        cmp = list(comparisons(shipping.test))
        if len(cmp) != 1 or len(fees) != 2:
            return
        limit = cmp[0][2]
    total = "최종결제금액" in assigns
    for is_member in ([False, True] if member else [False]):
        apply = not member or is_member
        prices = {10000: "일반", 0: "예외", 50000: "일반"}
        if limit is not None:
            boundary = limit
            if apply and "할인후금액" in names(shipping.test) and fraction < 1:
                boundary = math.ceil((limit+fixed)/(1-fraction))
            for price in around(boundary):
                if price >= 0:
                    prices[price] = "경계"
        samples = [(p, k, 1) for p, k in prices.items()]
        if "단가" in inputs:
            samples.extend([(15000, "일반", 3), (0, "예외", 0)])
        for price, kind, qty in samples:
            data = {"주문금액": price}
            if "단가" in inputs:
                data = {"단가": price / qty if qty else 5000, "수량": qty}
            if member:
                data["회원여부"] = is_member
            if apply and price < fixed:
                yield Case("예외", data, "할인액이 주문금액보다 클 때의 규칙", "최소 결제 금액을 정하세요.", True)
                continue
            cost = price - (price*fraction+fixed if apply else 0)
            fee = 0
            if "배송비" in inputs:
                fee = data["배송비"] = 2500
            elif shipping:
                free = value(shipping.test, {"주문금액": price, "할인후금액": cost})
                fee = fees[0 if free else 1]
            elif fees:
                fee = fees[0]
            expected = cost+fee if total else fee if fees else price
            yield Case(kind, data, expected, f"할인 후 금액 {cost:g}원, 배송비 {fee:g}원입니다. 적용 순서를 살펴보세요.")


def generate(goal, template, steps=""):
    tree = ast.parse(변환(template))
    inputs = re.findall(r"^(\w+) = 빈칸_\d+", template.split("# 2. 처리", 1)[0], re.M)
    if re.search(r"^# \[확인\]", template, re.M):
        return
    if "점수들" in inputs or "점수" in inputs:
        yield from exam_cases(tree, goal, inputs)
    elif "재고" in inputs and "주문수량" in inputs:
        for qty in (2, 4, 5, 6, 0, -1):
            ok = 0 < qty <= 5
            yield Case("일반" if qty == 2 else "경계" if qty >= 4 else "예외",
                       {"재고": 5, "주문수량": qty}, 5-qty if ok else "부족 또는 잘못된 수량 안내",
                       "재고와 같은 수량은 허용하고 0개와 초과 주문은 따로 처리하세요.", not ok)
    elif "주문금액" in inputs or "단가" in inputs:
        if not re.search("쿠폰|포인트|부가세|세금|수수료|환불|중복할인", goal):
            yield from checkout_cases(tree, inputs)
    elif "속력" in goal and "거리" in goal and "시간" in goal:
        for d, t in ((100, 2), (0, 3), (5, 2), (10, 0)):
            yield Case("예외" if not t else "일반", {"거리": d, "시간": t},
                       d/t if t else "시간이 0인 경우 안내", "거리와 시간의 단위, 0으로 나누는 경우를 확인하세요.", not t)
    elif re.search("두\\s*(수|숫자)", goal) and re.search("합계|더하|합을|더해", goal):
        for a, b in ((3, 5), (0, 0), (-2, 7)):
            yield Case("일반" if a > 0 else "경계", {"첫번째": a, "두번째": b},
                       a+b, "두 값을 모두 더했는지 확인하세요.")
    else:
        # Compare the truth value manually when the goal leaves output wording open.
        rules = set(re.findall(r"([가-힣A-Za-z_]\w*)\s*(>=|<=|>|<)\s*(-?\d+(?:\.\d+)?)", steps))
        if len(rules) == 1:
            key, sign, n = rules.pop()
            limit = float(n) if "." in n else int(n)
            for x in around(limit):
                yes = {">": x > limit, "<": x < limit, ">=": x >= limit, "<=": x <= limit}[sign]
                yield Case("경계", {key: x}, "조건 "+표시(yes),
                           f"{key} {sign} {limit}일 때 의도한 동작이 맞는지 확인하세요.", True)


class Trace:
    """Interpret assignments, comparisons and output only. Never call functions from a file."""
    def __init__(self, data):
        self.pending = data.copy()
        self.env = {}
        self.outputs = []
        self.line = 0

    def walk(self, body):
        for stmt in body:
            self.line = stmt.lineno
            match stmt:
                case ast.Assign(targets=[ast.Name(id=key)], value=expr):
                    if key in self.pending:
                        self.env[key] = self.pending.pop(key)
                    else:
                        if isinstance(expr, (ast.List, ast.Tuple)) and names(expr):
                            raise Manual
                        self.env[key] = value(expr, self.env)
                case ast.If(test=test, body=yes, orelse=no):
                    self.walk(yes if value(test, self.env) else no)
                case ast.Expr(value=ast.Call(func=ast.Name(id="출력"), args=args, keywords=[])) if args:
                    values = [value(a, self.env) for a in args]
                    if any(not isinstance(v, (int, float, str)) for v in values):
                        raise Manual
                    self.outputs.append((self.line, values[-1]))
                case ast.Pass():
                    continue
                case _:
                    raise Manual


def run_case(tree, case, bindings):
    trace = Trace(bindings)
    title = case.kind+" · "+case.describe()
    intro = f"예상 결과  {표시(case.expected)}\n"
    def result(status, text):
        return Finding(title, status, trace.line, intro+text+"\n"+case.hint)
    try:
        trace.walk(tree.body)
        if trace.pending:
            return result("직접 확인", "입력 변수를 연결하지 못했어요. 이름을 확인하세요.")
        if not trace.outputs:
            return result("직접 확인" if case.manual else "실패", "출력된 값이 없어요.")
        trace.line, actual = trace.outputs[-1]
        text = f"계산 결과  {str(표시(actual))[:100]}"
        if case.manual or len(trace.outputs) != 1:
            return result("직접 확인", text)
        if isinstance(case.expected, str):
            if actual not in ("합격", "불합격", "재시험"):
                return result("직접 확인", text)
            correct = actual == case.expected
        else:
            correct = type(actual) in (int, float) and math.isclose(actual, case.expected, abs_tol=1e-8)
        return result("통과" if correct else "실패", text)
    except NameError as err:
        if SLOT.fullmatch(str(err)):
            return result("빈칸", f"{err}을 먼저 채워 보세요.")
        return result("직접 확인", f"‘{err}’의 값을 찾지 못했어요.")
    except (ArithmeticError, TypeError, IndexError) as err:
        return result("실패", 안내(err, {}))
    except (Manual, RecursionError):
        return result("직접 확인", "자동 계산할 수 없는 동작이 있어요. 원본 파일은 실행하지 않았어요.")


def test_plan(goal, inputs, steps, output, template, source):
    try:
        cases = list(generate(goal, template, steps))
        if not cases:
            prompts = [s for s in steps.splitlines() if s.startswith("[확인]")]
            if prompts:
                return [Finding("답변 필요", "직접 확인", 0, s+" ‘시나리오와 답변 보기’에서 정해 주세요.") for s in prompts]
            return [Finding("예상값 직접 확인", "직접 확인", 0, "이 규칙은 자동 판정하기 어려워요. 다음 검증 안내를 참고하세요.\n"+
                template.partition("# 4. 검증 · ")[2][:600])]
        if not any(line.strip() and not line.lstrip().startswith("#") for line in source.splitlines()):
            return [Finding(c.kind+" · "+c.describe(), "직접 확인", 0,
                            f"예상 결과  {표시(c.expected)}\n코드를 작성한 뒤 다시 테스트하세요.\n"+c.hint) for c in cases]
        tree = practice_tree(source)
        if sum(1 for _ in ast.walk(tree)) > 4000:
            raise Manual
        targets = {n.id for n in ast.walk(tree) if isinstance(n, ast.Name) and isinstance(n.ctx, ast.Store)}
        rows = []
        for case in cases:
            data = case.inputs
            if set(data) in ({"거리", "시간"}, {"첫번째", "두번째"}) and {"입력값1", "입력값2"} <= targets:
                data = dict(zip(("입력값1", "입력값2"), data.values()))
            rows.append(run_case(tree, case, data))
        return rows
    except LayoutError as err:
        return [Finding("함수 연결", "직접 확인", err.line, str(err))]
    except (SyntaxError, tokenize.TokenError, ValueError) as err:
        return [Finding("문법", "문법", getattr(err, "lineno", None) or 1, 안내(err, {}))]
    except (Manual, RecursionError, ArithmeticError, NameError, TypeError):
        return [Finding("직접 확인", "직접 확인", 0, "시나리오의 기준값과 입력을 더 구체적으로 적어 주세요.")]


if __name__ == "__main__":
    data = [base64.b64decode(sys.stdin.buffer.readline()).decode() for _ in range(6)]
    for row in test_plan(*data):
        note = base64.b64encode((row.title+"\n"+row.note).encode()).decode()
        print(-1, row.line, row.status, note, sep="\t")
