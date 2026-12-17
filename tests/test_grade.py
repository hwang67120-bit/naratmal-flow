import unittest
from unittest.mock import patch

from naratmal.grade import grade


class GradeTests(unittest.TestCase):
    pattern = "# 1. 입력\n점수들 = 빈칸_1\n# 2. 처리\n평균 = 빈칸_2\n출력(평균)\n"

    def result(self, answer, data="[10, 20]"):
        code = self.pattern.replace("빈칸_1", data).replace("빈칸_2", answer)
        return grade(self.pattern, code)

    def test_partial(self):
        data, calculation = self.result("합계(점수들) / 길이(점수들)", "빈칸_1")
        self.assertEqual((data.status, calculation.status), ("빈칸", "통과"))

    def test_examples(self):
        self.assertEqual(self.result("합계(점수들) // 길이(점수들)")[1].status, "수정")
        self.assertIn("0으로", self.result("합계(점수들) / 0")[1].note)
        self.assertEqual(self.result("15")[1].status, "수정")
        self.assertEqual(self.result("빈칸_2", "'빈칸_1'")[0].status, "수정")
        self.assertEqual(self.result("합계(점수들) / 길이(점수들)", "[]")[0].status, "형식 확인")

    def test_no_execution(self):
        with patch("builtins.input", side_effect=AssertionError):
            self.assertEqual(self.result("input()")[1].status, "직접 확인")
        self.assertEqual(self.result("10 ** 1000000")[1].status, "직접 확인")
        self.assertEqual(self.result("점수들.clear()")[1].status, "직접 확인")

    def test_location(self):
        rows = grade(self.pattern, "# 메모\n"+self.pattern)
        self.assertEqual([r.line for r in rows], [3, 5])
        self.assertEqual(self.result("1 +")[0].status, "문법")
        self.assertEqual(self.result("점수")[1].status, "직접 확인")
