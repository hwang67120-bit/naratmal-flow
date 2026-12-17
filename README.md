# 나랏말 · Naratmal

빈 파일에서 어디부터 시작할지 막막할 때, 만들고 싶은 기능을 한글로 적고 입력과 처리, 출력을 따라가며 연습합니다. Python 3.11 이상이 필요합니다.

## 한글로 처음 실행하기

PyPI에 공개된 버전은 프로젝트 가상환경에서 설치합니다.

```console
python -m pip install naratmal-flow
```

아래 내용을 UTF-8로 저장하고 파일 이름을 주문.han으로 정하세요.

```text
주문금액 = 32000
할인후금액 = 주문금액 * 0.9
만약 할인후금액 >= 30000:
    배송비 = 0
아니면:
    배송비 = 3000
출력(할인후금액 + 배송비)
```

```console
python -m naratmal 실행 주문.han
python -m naratmal 실행 주문.han --흐름
```

할인 후 28,800원이므로 배송비 3,000원을 더해 31,800원이 됩니다. 주문금액을 34,000원으로 바꾸면 배송비가 어떻게 변할지 예상해 보세요. Tk를 사용할 수 있는 데스크톱에서는 --흐름도 옵션으로 한 단계씩 확인할 수 있습니다.

## PyCharm에서 연습하기

Naratmal 확장 1.0.1은 PyCharm 2026.3과 로컬 Python 인터프리터를 대상으로 합니다. 빈 .han 편집기를 우클릭하고 **나랏말 단계별 학습 모드**를 선택하세요. 분석과 힌트는 로컬 규칙에 기반하므로 결과를 직접 점검하세요. 학습 진도는 프로젝트별로 저장됩니다. 한글 코드도 Python으로 실행되므로 신뢰하는 파일만 실행하세요.

## 업데이트

Marketplace에서 설치한 경우 PyCharm의 Settings → Plugins → 톱니바퀴 → Update Plugins Automatically를 켜면 호환되는 업데이트가 재시작할 때 적용됩니다. 이 옵션은 다른 플러그인에도 적용됩니다. 디스크에서 설치한 경우 Marketplace 승인 후 Additional Info → Updates from에서 출처를 확인하세요.

.han 실행기와 검사기는 확장에 포함되어 함께 갱신됩니다. 별도 Python 환경에 설치한 라이브러리는 해당 환경에서 아래 명령으로 갱신합니다.

```console
python -m pip install --upgrade naratmal-flow
```

[소스와 이슈](https://github.com/hwang67120-bit/naratmal-flow) · MIT

## 소스에서 설치하기

공식 저장소 등록 전에도 이 저장소의 소스를 내려받아 프로젝트 가상환경에서 설치할 수 있습니다.

```console
python -m pip install .
python -m unittest discover -s tests
```

Windows에서 javac가 포함된 PyCharm 설치 경로를 지정하면 dist 폴더에 플러그인 ZIP이 생깁니다.

```powershell
python plugin/build.py "C:\Program Files\JetBrains\PyCharm 2026.3.1" dist
```

PyCharm의 Settings → Plugins → 톱니바퀴 → Install Plugin from Disk에서 생성된 ZIP을 선택하세요.
