import unittest
from unittest.mock import patch
from naratmal.review import review


class ScenarioReviewTest(unittest.TestCase):
    def compare(self, code, goal="온도가 30도 이상이면 경고를 표시한다. 기록을 저장한다."):
        rows = review(goal, "온도", "만약 온도 >= 30:", "경고", "# 2. 처리\n", code)
        return {r.title: r for r in rows}

    def test_not_text_search(self):
        rows = self.compare('# 저장()\n설명 = "출력(온도)"\n온도 = 32\n')
        self.assertEqual(rows["조건 · 온도 >= 30"].status, "빠짐")
        self.assertEqual(rows["출력 · 결과 표시"].status, "빠짐")
        self.assertEqual(rows["출력 · 저장"].status, "빠짐")

    def test_reversed_comparison(self):
        rows = self.compare("온도 = 32\n만약 30 <= 온도:\n    출력('경고')\n기록저장()")
        self.assertEqual(rows["조건 · 온도 >= 30"].line, 2)
        self.assertEqual(rows["출력 · 저장"].line, 4)
        self.assertEqual(rows["조건 · 온도 >= 30"].status, "찾음")

    def test_does_not_execute(self):
        with patch("builtins.input", side_effect=AssertionError):
            rows = self.compare("온도 = 입력()\n만약 온도 > 30:\n    출력(온도)")
        self.assertEqual(rows["조건 · 온도 >= 30"].status, "다름")

    def test_freeform(self):
        rows = self.compare("거리 = 100\n시간 = 0\n출력(거리 / 시간)", "거리와 시간을 입력받아 속력을 출력한다.")
        self.assertEqual(rows["조건 · 0으로 나누기"].status, "직접 확인")
        self.assertEqual(rows["처리 · 나누기"].line, 3)

    def test_output_order(self):
        rows = review("결과를 출력한다.", "", "", "결과", "결과 = 빈칸_1\n출력(결과)",
                      "출력(결과)\n결과 = 5")
        self.assertTrue(any(r.status == "다름" and r.line == 1 for r in rows))
