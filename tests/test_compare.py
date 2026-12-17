import io
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import patch

from naratmal.compare import compare
from 나랏말 import 실행, 도구


class CompareTests(unittest.TestCase):
    def check_run(self, source):
        result = compare(source)
        self.assertEqual(result.code.count("\n"), source.count("\n"))
        with redirect_stdout(io.StringIO()) as first:
            실행(source, 오류전달=True)
        with redirect_stdout(io.StringIO()) as second:
            exec(result.header + "\n" + result.code, {})
        self.assertEqual(first.getvalue(), second.getvalue())

    def test_examples(self):
        for file in (Path(__file__).resolve().parents[1] / "naratmal").glob("*.han"):
            with self.subTest(name=file.name):
                self.check_run(file.read_text(encoding="utf-8"))

    def test_no_execution(self):
        with patch("builtins.input", side_effect=AssertionError):
            result = compare("이름 = 입력('이름')\n발생 값오류('멈춤')")
        self.assertEqual(result.code, "이름 = input('이름')\nraise ValueError('멈춤')")

    def test_for(self):
        result = compare("반복 수를 범위(3)에서:\n    출력(수)\n")
        self.assertEqual(result.code, "for 수 in range(3):\n    print(수)\n")
        self.assertIn("반복 → for", result.notes[0])
        self.assertIn("범위 → range", result.notes[0])
        self.assertEqual(len(result.notes), 3)

    def test_literals_comments(self):
        result = compare("출력('🐣 만약 출력', '참', 끝='', 구분='!') # 출력\n")
        self.assertEqual(result.code, "print('🐣 만약 출력', '참', end='', sep='!') # 출력\n")
        self.check_run("출력('한글', 제곱근(9), 구분='-', 끝='!')")

    def test_imports(self):
        result = compare("출력(원주율, 제곱근(4), 무작위정수(1, 3))")
        self.assertEqual(result.header, "import math\nimport random")
        self.assertEqual(result.code, "print(math.pi, math.sqrt(4), random.randint(1, 3))")

    def test_names(self):
        result = compare("합계 = 3\n출력(합계)")
        self.assertEqual(result.code, "합계 = 3\nprint(합계)")
        self.assertIn("재정의",result.notes[0])
        self.assertEqual(compare("객체.출력(내용)").code,"객체.출력(내용)")
        self.assertEqual(compare("함수 기록(끝):\n    반환 끝").code,"def 기록(끝):\n    return 끝")

    def test_every_tool(self):
        from naratmal.compare import NAMES
        self.assertEqual(set(NAMES),set(도구))
        for name in 도구:
            with self.subTest(name=name):
                result = compare("대상 = "+name)
                scope = {}
                exec(result.header + "\n" + result.code, scope)
                if name != "출력":
                    self.assertEqual(scope["대상"],도구[name])

    def test_bad_syntax(self):
        with self.assertRaises(SyntaxError):
            compare("만약 참\n    출력('실패')")

    def test_empty(self):
        self.assertEqual(compare("").notes,[""])
        self.assertEqual(compare("# 만약\n\n").code,"# 만약\n\n")
