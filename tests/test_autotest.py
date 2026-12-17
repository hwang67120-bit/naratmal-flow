import unittest
from unittest.mock import patch
from naratmal import autotest


class AutoTests(unittest.TestCase):
    def cases(self, goal, template, code, steps=""):
        return autotest.test_plan(goal, "", steps, "", template, code)

    def test_without_code(self):
        rows = self.cases("온도가 30도 이상이면 경고", "", "# 시나리오", "만약 온도 >= 30:")
        self.assertEqual(len(rows), 3)
        self.assertIn("온도=30", rows[1].title)
        self.assertIn("조건 참", rows[1].note)
        self.assertTrue(all(r.status == "직접 확인" for r in rows))

    def test_undefined(self):
        rows = self.cases("합격 여부", "# [확인] 합격 기준", "", "[확인] 합격 기준은?")
        self.assertEqual(rows[0].title, "답변 필요")
        self.assertIn("합격 기준", rows[0].note)

    def test_no_side_effects(self):
        code = "첫번째 = 입력()\n두번째 = 입력()\n저장()\n출력(첫번째 + 두번째)"
        with patch("builtins.input", side_effect=AssertionError):
            rows = self.cases("두 수의 합계", "", code)
            self.assertEqual(len(rows), 3)
            self.assertTrue(all(r.status == "직접 확인" for r in rows))
            rows = self.cases("두 수의 합계", "", code.replace("저장()\n", ""))
            self.assertTrue(all(r.status == "통과" for r in rows))

    def test_product(self):
        template = "단가 = 빈칸_1\n수량 = 빈칸_2\n# 2. 처리\n주문금액 = 빈칸_3\n출력(주문금액)"
        rows = self.cases("단가와 수량으로 주문금액 계산", template, template.replace("빈칸_3", "단가"))
        self.assertTrue(any("수량=3" in r.title and r.status == "실패" for r in rows))

    def test_speed(self):
        rows = self.cases("거리와 시간으로 속력을 계산한다", "", "거리=0\n시간=2\n출력(거리/시간)")
        self.assertEqual([r.status for r in rows], ["통과", "통과", "통과", "실패"])
        self.assertEqual(rows[-1].line, 3)
        self.assertIn("0으로", rows[-1].note)

    def test_syntax(self):
        rows = self.cases("두 수의 합계", "", "만약 참\n    출력(1)")
        self.assertEqual(rows[0].status, "문법")
