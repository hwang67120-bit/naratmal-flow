"""Live path for .han programs. Trace events stay in this process."""
import ast
import queue
import reprlib
import sys
import threading
from dataclasses import dataclass

from 나랏말 import 실행, 도구, 표시


@dataclass(frozen=True)
class Step:
    line: int
    kind: str
    code: str
    scope: str = "전체"
    edge: str = ""
    values: tuple = ()


def preview(value, depth=0):
    # Do not invoke user-defined __repr__ or iterate an arbitrary object.
    t = type(value)
    if t in (bool, type(None)):
        return 표시(value)
    if t in (int, float, str):
        if t is int and value.bit_length() > 1024:
            return "(큰 정수)"
        return reprlib.repr(value)
    if t in (list, tuple, dict, set):
        if depth or t in (dict, set):
            return f"{'사전' if t is dict else '집합' if t is set else '목록'} {len(value)}개"
        items = [preview(v, 1) for v in value[:5]]
        if len(value) > 5:
            items.append("…")
        return "[" + ", ".join(items) + "]"
    return "객체"


class PathTrace:
    def __init__(self, source, emit):
        self.lines = source.splitlines()
        self.emit = emit
        self.frames = {}
        self.kinds = {}
        self.conditions = {}
        self.final = Step(0, "완료", "실행할 코드가 없어요.")

    def prepare(self, translated, filename):
        self.filename = filename
        for node in ast.walk(ast.parse(translated)):
            if isinstance(node, (ast.If, ast.While, ast.For)):
                self.kinds[node.lineno] = "조건" if isinstance(node, ast.If) else "반복"
                self.conditions[node.lineno] = node
            elif isinstance(node, ast.FunctionDef):
                self.kinds[node.lineno] = "함수 정의"
            elif isinstance(node, ast.Return):
                self.kinds[node.lineno] = "반환"
            elif isinstance(node, ast.Call) and isinstance(node.func, ast.Name):
                kind = {"입력": "입력", "input": "입력", "출력": "출력", "print": "출력"}
                if node.func.id in kind:
                    self.kinds.setdefault(node.lineno, kind[node.func.id])
        return self.trace

    def route(self, old, line):
        node = self.conditions.get(old)
        if node and old < node.body[0].lineno and line != old:
            entered = line == node.body[0].lineno
            if not entered and line <= node.body[-1].end_lineno and line > old:
                return ""
            if isinstance(node, ast.For):
                return "다음 값" if entered else "반복 끝"
            return "참" if entered else "거짓"
        return "다시 검사" if line <= old and line in self.conditions else ""

    def trace(self, frame, event, arg):
        if frame.f_code.co_filename != self.filename:
            return None
        scope = frame.f_code.co_name
        main = scope == "<module>"
        if main:
            scope = "전체"
        line = frame.f_lineno
        if event == "call":
            if not main:
                self.emit(Step(line, "호출", scope + " 시작", scope))
            return self.trace
        if event == "exception":
            # An exception can be handled. Don't report it as a false branch.
            self.frames.pop(frame, None)
            return self.trace
        if event not in ("line", "return"):
            return self.trace
        old, previous = self.frames.get(frame, (0, {}))
        now = {}
        for name, value in frame.f_locals.items():
            if name.startswith("__") or (name in 도구 and value is 도구[name]):
                continue
            if type(value) in (int, float, str, bool, list, dict, set, tuple, type(None)):
                now[name] = preview(value)
            if len(now) >= 50:
                break
        values = tuple((k, v, previous.get(k) != v) for k, v in now.items())
        if event == "return":
            self.frames.pop(frame, None)
            if not main and old:
                self.emit(Step(line, "복귀", scope + " 결과  " + preview(arg), scope, "", values))
            elif main and old:
                self.final = Step(0, "완료", "실행을 마쳤어요.", scope, "", values)
        elif 0 < line <= len(self.lines):
            self.frames[frame] = (line, now)
            self.emit(Step(line, self.kinds.get(line, "처리"), self.lines[line-1].strip(),
                           scope, self.route(old, line), values))
        return self.trace


class Session:
    """One pending step at a time. The UI releases the worker after showing it."""
    def __init__(self, source, path):
        self.source, self.path = source, path
        self.events = queue.Queue()
        self.gate = threading.Event()
        self.closed = threading.Event()
        self.exit_code = 0

    def emit(self, step):
        if self.closed.is_set():
            raise SystemExit(130)
        self.gate.clear()
        self.events.put(step)
        if step.kind != "완료":
            self.gate.wait()
            if self.closed.is_set():
                raise SystemExit(130)

    def run(self):
        observer = PathTrace(self.source, self.emit)
        try:
            실행(self.source, 파일=self.path, 시작줄=1, 오류전달=True, 관찰자=observer)
        except BaseException as exc:
            self.exit_code = 1
            if not self.closed.is_set():
                print(exc, file=sys.stderr)
                self.events.put(Step(0, "오류", str(exc)))
        else:
            self.events.put(observer.final)
        finally:
            observer.frames.clear()


class Board:
    colors = {"조건": "#e9b562", "반복": "#e9b562", "입력": "#80c5ff", "출력": "#46ddba",
              "호출": "#c4afff", "복귀": "#c4afff", "오류": "#ff9189", "완료": "#46ddba"}

    def __init__(self, root, session):
        import tkinter as tk
        self.root, self.session = root, session
        self.paused = self.finished = self.waiting = False
        self.history = []
        self.count = 0
        self.after_id = None
        root.title("나랏말  ·  실시간 흐름도  —  " + session.path.name)
        root.geometry("940x690")
        root.minsize(780, 520)
        root.configure(bg="#101923")
        root.protocol("WM_DELETE_WINDOW", self.close)
        font = ("맑은 고딕", 11)
        bar = tk.Frame(root, bg="#192736", padx=18, pady=13)
        bar.pack(fill="x")
        self.status = tk.StringVar(value="준비 중")
        tk.Label(bar, textvariable=self.status, fg="#86e6cd", bg="#192736",
                 font=("맑은 고딕", 13, "bold")).pack(side="left")
        self.delay = tk.IntVar(value=850)
        for label, cmd in [("닫기", self.close), ("한 단계", self.advance), ("일시 정지", self.toggle)]:
            btn = tk.Button(bar, text=label, command=cmd, font=font, relief="flat",
                            bg="#284057", fg="white", padx=12, pady=4)
            btn.pack(side="right", padx=4)
            if label == "일시 정지":
                self.play = btn
            elif label == "한 단계":
                self.single = btn
        tk.Scale(bar, from_=100, to=2000, resolution=50, orient="horizontal", length=135,
                 variable=self.delay, label="단계 간격 (ms)", font=("맑은 고딕", 9),
                 bg="#192736", fg="white", highlightthickness=0).pack(side="right", padx=14)
        panes = tk.PanedWindow(root, orient="horizontal", bg="#253447", sashwidth=5)
        panes.pack(fill="both", expand=True)
        self.canvas = tk.Canvas(panes, bg="#101923", highlightthickness=0)
        panes.add(self.canvas, minsize=430, stretch="always")
        self.info = tk.Text(panes, width=32, wrap="char", bg="#152130", fg="#dbe6f2",
                            font=font, padx=16, pady=16, relief="flat", spacing3=5)
        self.info.tag_configure("active", foreground="#63e1c2")
        self.info.tag_configure("title", foreground="#9ebde5", font=("맑은 고딕", 11, "bold"))
        self.info.configure(state="disabled")
        panes.add(self.info, minsize=255, stretch="never")
        self.canvas.bind("<Configure>", lambda e: self.draw())
        tk.Label(root, text="밝은 테두리는 현재 단계입니다.  입력과 출력은 PyCharm 실행 창에서 확인하세요.",
                 bg="#192736", fg="#c2d2e3", font=("맑은 고딕", 10), pady=9).pack(fill="x")
        root.after(30, self.poll)

    def cancel(self):
        if self.after_id is not None:
            self.root.after_cancel(self.after_id)
            self.after_id = None

    def close(self):
        self.cancel()
        self.session.closed.set()
        self.session.gate.set()
        self.root.destroy()

    def toggle(self):
        self.paused = not self.paused
        self.play.configure(text="계속" if self.paused else "일시 정지")
        self.cancel()
        if not self.paused:
            self.release()

    def advance(self):
        if not self.paused:
            self.toggle()
        self.release()

    def release(self):
        self.after_id = None
        if self.waiting and not self.finished:
            self.waiting = False
            self.session.gate.set()

    def poll(self):
        try:
            step = self.session.events.get_nowait()
        except queue.Empty:
            self.root.after(30, self.poll)
            return
        self.count += 1
        self.history = self.history[-9:] + [step]
        self.finished = step.kind in ("완료", "오류")
        self.waiting = not self.finished
        self.status.set(f"{self.count} 단계   ·   {step.kind}")
        self.draw()
        t = self.info
        t.configure(state="normal")
        t.delete("1.0", "end")
        t.insert("end", f"{step.scope}   /   {step.kind}\n", "title")
        t.insert("end", step.code + "\n\n")
        t.insert("end", "현재 변수  ·  바뀐 값은 민트색\n", "title")
        for name, value, changed in step.values:
            t.insert("end", f"{name} = {value}\n", "active" if changed else "")
        t.configure(state="disabled")
        if self.finished:
            self.play.configure(state="disabled")
            self.single.configure(state="disabled")
            return
        if not self.paused:
            self.after_id = self.root.after(self.delay.get(), self.release)
        self.root.after(30, self.poll)

    def draw(self):
        c = self.canvas
        c.delete("all")
        w, h = c.winfo_width(), c.winfo_height()
        x = w//2
        visible = self.history[-max(1, h//100):]
        y = max(50, (h - len(visible)*100)//2 + 48)
        for i, step in enumerate(visible):
            active = i == len(visible)-1
            color = self.colors.get(step.kind, "#91baf5")
            if i:
                c.create_line(x, y-68, x, y-33, arrow="last", width=2, fill="#8297b0")
                c.create_text(x+15, y-50, anchor="w", text=step.edge, fill="#e9b562",
                              font=("맑은 고딕", 10, "bold"))
            a, b = 20, w-20
            d = 32 if step.kind in ("조건", "반복") else 8
            c.create_polygon(a,y, a+d,y-31, b-d,y-31, b,y, b-d,y+31, a+d,y+31,
                             fill="#21384d" if active else "#192635",
                             outline=color if active else "#384b60", width=3 if active else 1)
            label = f"{step.line}줄   ·   {step.kind}" if step.line else step.kind
            c.create_text(x,y-12,text=label,fill=color,font=("맑은 고딕",10,"bold"))
            code = step.code.split("\n")[0]
            size = max(12, (w-116)//15)
            c.create_text(x,y+11,text=code[:size]+("…" if len(code)>size else ""),
                          fill="#ffffff" if active else "#c9d6e5",font=("맑은 고딕",11))
            y += 100


def show(source, path):
    try:
        import tkinter as tk
    except ImportError:
        raise SystemExit("흐름도를 열려면 Tk가 포함된 Python이 필요합니다.") from None
    try:
        root = tk.Tk()
    except tk.TclError:
        raise SystemExit("화면을 열 수 없어요. 로컬 Python과 Tk 설정을 확인하세요.") from None
    session = Session(source, path)
    Board(root, session)
    worker = threading.Thread(target=session.run, daemon=True)
    worker.start()
    root.mainloop()
    if session.exit_code:
        raise SystemExit(session.exit_code)
