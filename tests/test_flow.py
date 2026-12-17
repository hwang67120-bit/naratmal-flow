import io
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path

from naratmal import 연습
from 나랏말 import 실행, 나랏말오류

class FlowTests(unittest.TestCase):
    def test_scenarios(self):
        for key, before, after, expected in [
            ('조건', '29999', '29999', '배송비 3000 원'),
            ('조건', '29999', '30000', '배송비 0 원'),
            ('합산', '800', '800', '남은 돈 4500 원'),
            ('합산', '[1200, 3500, 800]', '[]', '남은 돈 10000 원'),
            ('변환', '125', '125', '2분 5초'),
            ('변환', '125', '60', '1분 0초'),
        ]:
            with self.subTest(key=key, value=after):
                code = 연습(key, "연습\nraise AssertionError()").replace(before, after)
                with redirect_stdout(io.StringIO()) as buf:
                    exec(code, {})
                self.assertIn('함수로 이동', buf.getvalue())
                self.assertIn('결과 =', buf.getvalue())
                self.assertEqual(buf.getvalue().splitlines()[-1], expected)

    def test_keep_file(self):
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder) / '연습.py'
            file.write_bytes(b'original')
            result = subprocess.run([sys.executable,'-m','naratmal','시작','조건',str(file)], capture_output=True)
            self.assertEqual(result.returncode, 2)
            self.assertEqual(file.read_bytes(), b'original')

    def test_error(self):
        trace = sys.gettrace()
        with self.assertRaisesRegex(나랏말오류, '0으로'):
            실행('값 = 1 / 0', 오류전달=True)
        self.assertIs(trace,sys.gettrace())

    def test_function(self):
        result = 실행('함수 두배(수):\n    반환 수 * 2', 오류전달=True)
        self.assertEqual(result['두배'](7),14)
