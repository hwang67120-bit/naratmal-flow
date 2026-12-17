import io
import sys
import threading
import unittest
from contextlib import redirect_stdout, redirect_stderr
from pathlib import Path

from naratmal.diagram import Session, PathTrace
from 나랏말 import 실행


class DiagramTests(unittest.TestCase):
    def collect(self, source):
        steps = []
        trace = PathTrace(source, steps.append)
        before = sys.gettrace()
        with redirect_stdout(io.StringIO()) as console:
            실행(source, 관찰자=trace)
        self.assertIs(sys.gettrace(), before)
        self.assertFalse(trace.frames)
        return steps + [trace.final], console.getvalue()

    def test_both_paths(self):
        for amount, edge, result in [(29999, "거짓", "3000"), (30000, "참", "0")]:
            steps, text = self.collect(f"금액 = {amount}\n만약 금액 >= 30000:\n    배송비 = 0\n아니면:\n    배송비 = 3000\n출력(배송비)")
            self.assertEqual(steps[2].edge, edge)
            self.assertEqual(steps[3].kind, "출력")
            self.assertIn(("배송비", result, True), steps[3].values)
            self.assertEqual(text.strip(), result)

    def test_loop_and_return(self):
        steps, text = self.collect("함수 더하기(끝):\n    누적 = 0\n    반복 수를 범위(1, 끝)에서:\n        누적 += 수\n    반환 누적\n결과 = 더하기(4)\n출력(결과)")
        self.assertEqual(sum(x.edge == "다음 값" for x in steps), 3)
        self.assertEqual(sum(x.edge == "반복 끝" for x in steps), 1)
        self.assertIn("더하기 결과  6", [x.code for x in steps])
        self.assertEqual(text.strip(), "6")

    def test_error_empty_and_syntax(self):
        for src, kind in [("# 메모", "완료"), ("만약 참", "오류"), ("값 = 1 / 0", "오류")]:
            s = Session(src, Path("확인.han"))
            s.emit = s.events.put
            with redirect_stderr(io.StringIO()):
                s.run()
            self.assertEqual(list(s.events.queue)[-1].kind, kind)

    def test_gate_and_close(self):
        s = Session("값 = 1\n동안 참:\n    값 += 1", Path("멈춤.han"))
        t = threading.Thread(target=s.run, daemon=True)
        t.start()
        try:
            self.assertEqual(s.events.get(timeout=2).line, 1)
            self.assertTrue(s.events.empty())
            s.gate.set()
            self.assertEqual(s.events.get(timeout=2).line, 2)
        finally:
            s.closed.set()
            s.gate.set()
            t.join(2)
        self.assertFalse(t.is_alive())

    def test_long_path(self):
        steps, text = self.collect("반복 수를 범위(400)에서:\n    값 = 수\n출력(값)")
        self.assertGreater(len(steps), 400)
        self.assertEqual(text.strip(), "399")
