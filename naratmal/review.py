"""Find evidence for individual scenario requirements without running the file."""
import ast
import base64
import re
import sys
import tokenize
from dataclasses import dataclass
from 나랏말 import 변환, 안내
from .grade import SLOT, Manual, value, order_cases
from .parts import practice_tree, LayoutError

OPS = {ast.Gt: ">", ast.GtE: ">=", ast.Lt: "<", ast.LtE: "<=", ast.Eq: "==", ast.NotEq: "!="}
FLIP = {">": "<", ">=": "<=", "<": ">", "<=": ">=", "==": "==", "!=": "!="}


@dataclass
class Finding:
    title: str
    status: str
    line: int
    note: str


def nodes(expr, kind):
    return [n for n in ast.walk(expr) if isinstance(n, kind)]


def names(expr):
    return {n.id for n in nodes(expr, ast.Name)}


def incomplete(expr):
    return any(SLOT.fullmatch(n) for n in names(expr))


def call_name(call):
    return getattr(call.func, "id", getattr(call.func, "attr", ""))


def literal(expr):
    if isinstance(expr, ast.Constant) and type(expr.value) in (int, float):
        return expr.value
    if isinstance(expr, ast.UnaryOp) and isinstance(expr.op, ast.USub):
        n = literal(expr.operand)
        return -n if n is not None else None
    return None


def comparisons(tree):
    for test in nodes(tree, ast.Compare):
        left = test.left
        for op, right in zip(test.ops, test.comparators):
            sign = OPS.get(type(op))
            if sign and literal(right) is not None:
                yield left, sign, literal(right), test
            elif sign and literal(left) is not None:
                yield right, FLIP[sign], literal(left), test
            left = right


def assignments(tree):
    result = {}
    for stmt in nodes(tree, (ast.Assign, ast.AnnAssign, ast.AugAssign)):
        if stmt.value is None:
            continue
        for target in stmt.targets if isinstance(stmt, ast.Assign) else [stmt.target]:
            for name in nodes(target, ast.Name):
                result.setdefault(name.id, []).append(stmt)
    return result


def review(goal, inputs, steps, output, template, source):
    if len(source) > 60000:
        return [Finding("파일 크기", "직접 확인", 0, "6만 자 이하의 연습 파일만 비교할 수 있어요.")]
    try:
        tree = practice_tree(source)
        expected = ast.parse(변환(template))
    except LayoutError as err:
        return [Finding("함수 연결", "직접 확인", err.line, str(err))]
    except (SyntaxError, tokenize.TokenError, ValueError, RecursionError) as err:
        return [Finding("문법", "문법", getattr(err, "lineno", None) or 1, 안내(err, {}))]
    lines = source.splitlines()
    wanted, actual = assignments(expected), assignments(tree)
    calls = nodes(tree, ast.Call)
    conditions = nodes(tree, (ast.If, ast.IfExp, ast.While))
    got = [item for stmt in conditions for item in comparisons(stmt.test)]
    findings = []
    compact = re.sub(r"\s+", "", goal)
    first = template.split("# 2. 처리", 1)[0]

    def add(title, status, node, note):
        line = node.lineno if node else 0
        if line and line <= len(lines):
            note += "\n\n작성한 코드\n" + lines[line-1].strip()[:180]
        findings.append(Finding(title, status, line, note))

    def found(title, node, note):
        if incomplete(node):
            add(title, "빈칸", node, "이 부분에 아직 채우지 않은 빈칸이 있어요.")
        else:
            add(title, "찾음", node, note)

    def absent(title, hint):
        add(title, "빠짐", None, hint+" 다른 이름이나 함수로 구현했다면 직접 확인하세요.")

    # Compare input roles, including function parameters and loop variables.
    bindings = {n.id: n for n in nodes(tree, ast.Name) if isinstance(n.ctx, ast.Store)}
    bindings.update({n.arg: n for n in nodes(tree, ast.arg)})
    aliases = {"회원여부": ("회원", "회원등급"), "점수들": ("점수목록", "성적목록"),
               "주문금액": ("상품금액", "구매금액"), "주문수량": ("구매수량", "판매수량", "요청수량"),
               "재고": ("재고수량",), "단가": ("가격", "상품가격")}
    input_names = re.findall(r"^(\w+) = 빈칸_\d+", first, re.M)
    labels = re.split("[,;]", inputs)
    for i, key in enumerate(input_names):
        label = key
        if key.startswith("입력값") and i < len(labels):
            label = re.sub(r"\s+", "", labels[i]) or key
        title = "입력 · "+label
        match = next((k for k in (key, label, *aliases.get(key, ())) if k in bindings), None)
        if match in actual:
            found(title, actual[match][0], "이름에 값을 넣는 부분을 찾았어요.")
        elif match:
            found(title, bindings[match], "함수나 반복에서 받는 값을 찾았어요.")
        elif not bindings:
            absent(title, "처음에 필요한 값을 준비하세요.")
        else:
            add(title, "직접 확인", None, "같은 이름을 찾지 못했어요. 어떤 변수가 이 입력을 맡는지 확인하세요.")

    # Thresholds from resolved answers and from conditions outside specialized templates.
    rules = []
    for left, op, amount, _ in comparisons(expected):
        if isinstance(left, ast.Name):
            rules.append((left.id, op, amount))
    for key, op, amount in re.findall(r"([가-힣A-Za-z_]\w*)\s*(>=|<=|>|<)\s*(-?\d+(?:\.\d+)?)", steps):
        if key == "할인전금액" and "주문금액" in wanted:
            key = "주문금액"
        if key not in ("주문수량", "비교할값") and (key, op, float(amount)) not in rules:
            rules.append((key, op, float(amount)))
    for key, op, amount in dict.fromkeys(rules):
        title = f"조건 · {key} {op} {amount:g}"
        choices = [r for r in got if isinstance(r[0], ast.Name) and r[0].id in {key, *aliases.get(key, ())}]
        exact = next((n for _, sign, num, n in choices if sign == op and num == amount), None)
        if exact:
            found(title, exact, "비교 대상과 기준값, 경계 포함 여부가 같아요.")
        elif choices:
            _, sign, num, node = min(choices, key=lambda r: abs(r[2]-amount))
            tip = "기준과 같은 값도 포함할지 살펴보세요." if num == amount else "기준값과 단위를 확인하세요."
            add(title, "다름", node, f"작성한 조건은 {key} {sign} {num:g}입니다. {tip}")
        elif got or conditions:
            pending = next((c.test for c in conditions if incomplete(c.test)), None)
            if pending:
                found(title, pending, "")
            elif key in actual and not any(key in names(c.test) for c in conditions):
                absent(title, "값을 준비했지만 이 값을 검사하는 조건을 찾지 못했어요.")
            else:
                same = next((n for _, sign, num, n in got if sign == op and num == amount), None)
                add(title, "직접 확인", same, "다른 변수나 계산식으로 비교했는지 확인하세요.")
        else:
            absent(title, "해당 조건을 판단하는 부분을 찾지 못했어요.")

    for expr in nodes(expected, ast.BoolOp):
        match = next((n for n in nodes(tree, ast.BoolOp) if names(n) == names(expr)), None)
        join = "그리고" if isinstance(expr.op, ast.And) else "또는"
        if match:
            if type(match.op) is type(expr.op):
                found("조건 · "+join, match, "조건을 연결하는 방식이 같아요.")
            else:
                add("조건 · "+join, "다름", match, "두 조건을 모두 만족해야 하는지, 하나만 만족해도 되는지 확인하세요.")
        else:
            add("조건 · "+join, "직접 확인", None, "조건을 나눠 썼다면 한쪽만 맞는 경우를 확인하세요.")

    if "주문수량" in wanted and "재고" in wanted:
        title = "조건 · 재고와 주문 수량"
        check = next((c.test for c in conditions if "재고" in names(c.test) and
                      names(c.test) & {"주문수량", "요청수량", "구매수량", "판매수량"}), None)
        if check:
            try:
                answers = [value(check, {"재고": 5, "주문수량": q}) for q in (0, 3, 5, 6)]
                if answers == [False, True, True, False]:
                    found(title, check, "재고가 5개일 때 0·3·5·6개 주문을 비교했어요.")
                elif answers == [True, False, False, True]:
                    add(title, "직접 확인", check, "주문할 수 없는 경우를 먼저 검사했어요. 차감하는 분기를 확인하세요.")
                else:
                    add(title, "다름", check, "0개와 초과 주문은 제외하고 재고와 같은 수량은 허용하는지 확인하세요.")
            except (Manual, ArithmeticError, IndexError, NameError, TypeError, RecursionError):
                add(title, "직접 확인", check, "재고가 부족할 때의 처리를 확인하세요.")
        elif not any(incomplete(c.test) for c in conditions):
            absent(title, "차감하기 전에 재고와 주문 수량을 비교하세요.")
        deductions = [n for n in nodes(tree, ast.BinOp) if isinstance(n.op, ast.Sub) and "재고" in names(n)]
        deductions += [n for n in nodes(tree, ast.AugAssign) if isinstance(n.op, ast.Sub) and "재고" in names(n.target)]
        if deductions:
            found("처리 · 재고 차감", deductions[0], "재고 수량을 빼는 식을 찾았어요. 차감 방향과 시점을 확인하세요.")
        elif not any(incomplete(n) for n in actual.get("결과", [])):
            absent("처리 · 재고 차감", "주문 수량만큼 재고가 줄어드는지 확인하세요.")

    expected_if = nodes(expected, ast.If)
    if any(n.orelse for n in expected_if) or re.search("아니면|그렇지않으면|그외에는", compact):
        branch = next((c for c in conditions if c.orelse), None)
        if branch:
            found("조건 · 반대 경우", branch.orelse[0], "조건이 맞지 않을 때 실행할 부분을 찾았어요.")
        else:
            absent("조건 · 반대 경우", "조건이 거짓인 경우에도 결과가 정해지는지 확인하세요.")

    def calculation(key, cases, advice):
        title = "처리 · "+key
        options = actual.get(key, [])
        if not options:
            absent(title, "중간값을 계산하는 부분을 찾지 못했어요.")
            return
        stmt = options[-1]
        if incomplete(stmt):
            found(title, stmt, "")
            return
        for env, target in cases:
            try:
                x = value(stmt.value, env)
                if type(x) not in (float, int) or abs(x-target) > 1e-7:
                    context = ", ".join(f"{k}={v}" for k, v in env.items())
                    add(title, "다름", stmt, f"{context}일 때 예상 {target:g}, 계산 결과 {str(x)[:48]}. "+advice)
                    return
            except (Manual, TypeError, ArithmeticError, NameError, IndexError, RecursionError):
                add(title, "직접 확인", stmt, advice)
                return
        found(title, stmt, "예시 값으로 계산식을 확인했어요.")

    if "평균" in wanted:
        calculation("평균", [({"점수들": x}, sum(x)/len(x)) for x in ([30, 71], [5], [1, 2, 6])],
                    "점수 합계를 실제 개수로 나눴는지 보세요.")
        guard = next((c.test for c in conditions if "점수들" in names(c.test)), None)
        if guard:
            found("조건 · 빈 목록", guard, "점수 목록을 검사하는 조건을 찾았어요. 빈 목록일 때 나누지 않는지 확인하세요.")
        else:
            absent("조건 · 빈 목록", "점수가 없으면 나누기 전에 먼저 처리하세요.")
    if "단가" in wanted and "주문금액" in wanted:
        calculation("주문금액", [({"단가": 1200, "수량": 3}, 3600), ({"단가": 500, "수량": 2}, 1000)],
                    "한 상품의 단가와 수량을 곱했는지 보세요.")
    if "할인액" in wanted:
        if "회원여부" in wanted:
            member = next((c.test for c in conditions if names(c.test) & {"회원여부", "회원", "회원등급"}), None)
            if member:
                found("조건 · 회원 할인", member, "회원 여부를 판단하는 조건을 찾았어요.")
            else:
                absent("조건 · 회원 할인", "할인이 회원에게만 적용되는지 확인하세요.")
        expr = wanted["할인액"][-1].value
        if isinstance(expr, ast.BinOp):
            rate = expr.left.right.value
            calculation("할인액", [({"주문금액": p}, p*rate/100) for p in (10000, 35000)], f"설정한 할인율은 {rate}%예요.")
        elif literal(expr) is not None:
            calculation("할인액", [({}, literal(expr))], "정한 고정 할인액을 확인하세요.")
    if "할인후금액" in wanted:
        calculation("할인후금액", order_cases(template.splitlines(), False),
                    "원래 금액에서 할인액을 빼세요.")

    def branch_fees(root):
        for stmt in nodes(root, ast.If):
            if not stmt.orelse:
                continue
            pair = []
            for branch in (stmt.body, stmt.orelse):
                fee = next((a for a in branch if isinstance(a, ast.Assign) and
                            isinstance(a.targets[0], ast.Name) and a.targets[0].id == "배송비"), None)
                if fee is not None and literal(fee.value) is not None:
                    pair.append(literal(fee.value))
            if len(pair) == 2:
                return stmt, pair
        return None, []

    wanted_if, wanted_fees = branch_fees(expected)
    real_if, real_fees = branch_fees(tree)
    if wanted_if and real_if and wanted_fees != real_fees:
        if ast.dump(wanted_if.test) == ast.dump(real_if.test):
            add("조건 · 배송비 분기", "다름", real_if,
                f"조건이 참일 때 {wanted_fees[0]}원, 거짓일 때 {wanted_fees[1]}원이어야 해요. 작성한 순서는 {real_fees}입니다.")
        elif wanted_fees == real_fees[::-1]:
            add("조건 · 배송비 분기", "직접 확인", real_if, "조건과 금액 순서를 함께 뒤집었는지 확인하세요.")
    for stmt in wanted.get("배송비", []):
        fee = literal(stmt.value)
        if fee is None:
            continue
        title = f"처리 · 배송비 {fee:g}원"
        assignments_found = actual.get("배송비", [])
        hit = next((a for a in assignments_found if literal(a.value) == fee), None)
        if hit:
            found(title, hit, "배송비를 정하는 대입문을 찾았어요.")
        elif assignments_found:
            item = assignments_found[-1]
            if incomplete(item):
                found(title, item, "")
            else:
                add(title, "다름" if literal(item.value) is not None else "직접 확인", item, "정한 배송비가 해당 조건에 적용되는지 확인하세요.")
        else:
            absent(title, "배송비를 정하는 코드를 찾지 못했어요.")
    if "최종결제금액" in wanted:
        title = "처리 · 최종 결제 금액"
        if "최종결제금액" in actual:
            stmt = actual["최종결제금액"][-1]
            if re.search("쿠폰|포인트|수수료|세금|부가세|환불", compact):
                add(title, "직접 확인", stmt, "시나리오에 적은 각 조정 항목이 한 번씩 반영되는지 확인하세요.")
            else:
                calculation("최종결제금액", order_cases(template.splitlines(), True),
                            "할인액과 배송비를 적용하는 순서를 확인하세요.")
        else:
            absent(title, "결제할 금액을 계산하는 부분을 찾지 못했어요.")

    def action(title, matches, advice):
        if matches:
            found(title, matches[0], "관련 동작을 찾았어요. "+advice)
        else:
            absent(title, advice)

    if re.search("반복|하나씩|각각|학생별|상품별", compact):
        action("처리 · 반복", nodes(tree, (ast.For, ast.While, ast.ListComp, ast.GeneratorExp)), "각 항목에 적용되는지 확인하세요.")
    if "정렬" in compact:
        action("처리 · 정렬", [c for c in calls if call_name(c) in ("정렬", "sort", "sorted")], "정렬 기준과 방향을 확인하세요.")
    if "평균" not in wanted and re.search("합계|합산|총합|두수.{0,8}더", compact):
        sums = [c for c in calls if call_name(c) in ("합계", "sum")]
        sums += [n for n in nodes(tree, (ast.BinOp, ast.AugAssign)) if isinstance(n.op, ast.Add)]
        action("처리 · 합계", sums, "모든 항목을 더했는지 확인하세요.")
    if "평균" not in wanted and re.search("속력|나누기|나누어|나눠", compact):
        divisions = [n for n in nodes(tree, ast.BinOp) if isinstance(n.op, (ast.Div, ast.FloorDiv))]
        action("처리 · 나누기", divisions, "나누는 순서와 0인 경우를 확인하세요.")
        if divisions:
            denominator = names(divisions[0].right)
            if denominator and not any(names(c.test) & denominator for c in conditions):
                add("조건 · 0으로 나누기", "직접 확인", divisions[0], "나누는 값이 0일 때의 처리를 찾지 못했어요.")
    if re.search("출력|표시|보여|알려|안내", compact) or (output and not re.search("저장|전송|반환|기록", compact)):
        prints = [c for c in calls if call_name(c) in ("출력", "print")]
        result = next((n for n in ("최종결제금액", "결과", "배송비", "주문금액") if n in wanted), None)
        if result and prints and result in actual:
            use = next((n for n in prints if result in names(n)), None)
            if use is None:
                add("출력 · 결과 표시", "직접 확인", prints[0], f"출력문에 {result} 값이 들어가는지 확인하세요.")
            elif use.lineno < actual[result][0].lineno:
                add("순서 · 계산 후 출력", "다름", use, f"{result} 값을 먼저 정한 다음 출력하세요.")
            else:
                found("출력 · 결과 표시", use, f"{result} 값을 출력하는 부분을 찾았어요.")
        else:
            action("출력 · 결과 표시", prints, "사용자가 볼 결과를 출력하세요.")
    if "반환" in compact:
        action("출력 · 반환", nodes(tree, ast.Return), "계산 결과를 호출한 곳에 돌려주세요.")
    if re.search("저장|기록", compact):
        action("출력 · 저장", [c for c in calls if re.search("저장|기록|write|save", call_name(c))], "결과를 어디에 저장할지 확인하세요.")
    if re.search("전송|보낸다|보내", compact):
        action("출력 · 전송", [c for c in calls if re.search("전송|보내|send", call_name(c))], "전송할 값과 대상을 확인하세요.")
    for step in steps.splitlines():
        if step.startswith("[확인]") or step.startswith("[답변] 최종 결제 금액 계산 순서"):
            add("규칙 · 직접 확인", "직접 확인", None, step)
    for slot in nodes(tree, ast.Name):
        if SLOT.fullmatch(slot.id) and not any(f.line == slot.lineno and f.status == "빈칸" for f in findings):
            found("미완성 · "+slot.id, slot, "")
    if not findings or re.search("처리[:：]", compact) or not any(f.title.startswith(("처리 ·", "조건 ·")) for f in findings):
        add("처리 · 구현 순서", "직접 확인", None, steps[:800] or "시나리오를 구체적으로 적어 보세요.")
    return findings


if __name__ == "__main__":
    data = [base64.b64decode(sys.stdin.buffer.readline()).decode() for _ in range(6)]
    for row in review(*data):
        note = base64.b64encode((row.title+"\n"+row.note).encode()).decode()
        print(-1, row.line, row.status, note, sep="\t")
