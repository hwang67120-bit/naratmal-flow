"""Read the generated, single-use function layout for the practice tools.

Only expand calls with the same ordered names as their parameters. Keep the
original source offsets. Never invoke any function in a learner's file.
"""
import ast

from 나랏말 import 변환


class LayoutError(Exception):
    def __init__(self, node, note):
        self.line = node.lineno
        super().__init__(note)


def practice_tree(source):
    tree = ast.parse(변환(source))
    if not source.startswith("# 나랏말 빈칸 연습 · 기능별 함수"):
        return tree
    pending = {}
    seen = set()

    def take(call, target):
        if not isinstance(call, ast.Call) or not isinstance(call.func, ast.Name):
            return None
        if call.func.id not in seen:
            return None
        fn = pending.pop(call.func.id, None)
        if fn is None:
            raise LayoutError(call, "같은 함수를 여러 번 호출하면 자동으로 비교하기 어려워요.")
        args = fn.args
        if (args.defaults or args.kw_defaults or args.vararg or args.kwarg or args.posonlyargs
                or args.kwonlyargs or call.keywords or fn.decorator_list
                or [a.arg for a in args.args] != [getattr(a, "id", None) for a in call.args]):
            raise LayoutError(call, "함수에 전달하는 값의 이름과 순서가 받는 값과 같은지 확인하세요.")
        result = fn.body[-1]
        if not isinstance(result, ast.Return) or result.value is None:
            raise LayoutError(result, "함수 마지막에 돌려줄 값을 반환하세요.")
        if target is None:
            if len(fn.body) != 1:
                raise LayoutError(fn, "조건 함수는 반환하는 식을 한 줄로 적어 주세요.")
            return result.value
        if not isinstance(result.value, ast.Name) or result.value.id != target:
            raise LayoutError(result, "함수가 돌려주는 값과 호출한 곳에서 받는 변수 이름을 확인하세요.")
        body = fn.body[:-1]
        if not body or not any(isinstance(n, ast.Name) and isinstance(n.ctx, ast.Store)
                               and n.id == target for stmt in body for n in ast.walk(stmt)):
            raise LayoutError(result, "반환할 변수에 값을 먼저 넣어 주세요.")
        for stmt in body:
            if any(isinstance(n, (ast.FunctionDef, ast.Return, ast.Global, ast.Nonlocal))
                   for n in ast.walk(stmt)):
                raise LayoutError(stmt, "추가 함수나 중간 반환이 있는 경우에는 직접 확인하세요.")
        return body

    def expand(body, top=False):
        rows = []
        for stmt in body:
            if top and isinstance(stmt, ast.FunctionDef):
                if stmt.name in seen:
                    raise LayoutError(stmt, "같은 함수 이름이 두 번 나와요.")
                pending[stmt.name] = stmt
                seen.add(stmt.name)
                continue
            if isinstance(stmt, ast.Assign) and len(stmt.targets) == 1 and isinstance(stmt.targets[0], ast.Name):
                block = take(stmt.value, stmt.targets[0].id)
                if block is not None:
                    rows.extend(block)
                    continue
            if isinstance(stmt, ast.If):
                test = take(stmt.test, None)
                if test is not None:
                    stmt.test = test
                stmt.body = expand(stmt.body)
                stmt.orelse = expand(stmt.orelse)
            rows.append(stmt)
        return rows

    tree.body = expand(tree.body, True)
    if pending:
        fn = next(iter(pending.values()))
        raise LayoutError(fn, f"‘{fn.name}’ 함수를 실행 순서에서 호출했는지 확인하세요.")
    return tree
