"""python plugin/build.py <PyCharm 폴더> <배포 폴더>"""
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import tomllib
from xml.etree.ElementTree import parse

root = Path(__file__).resolve().parent
version = parse(root/'META-INF/plugin.xml').findtext('version')
project = root.parent
if version != tomllib.loads((project/'pyproject.toml').read_text(encoding='utf-8'))['project']['version']:
    raise ValueError('플러그인과 라이브러리 버전이 다릅니다.')
ide, out = map(Path, sys.argv[1:])
out.mkdir(exist_ok=True, parents=True)
with tempfile.TemporaryDirectory() as temp:
    classes = Path(temp)
    subprocess.run([str(ide/'jbr/bin/javac'), '-encoding', 'UTF-8', '-proc:none',
                    '-classpath', str(ide/'lib/*'), '-d', temp, *map(str,root.glob('*.java'))], check=True)
    jar = classes/'naratmal.jar'
    with ZipFile(jar, 'w', ZIP_DEFLATED) as package:
        package.write(root/'META-INF/plugin.xml', 'META-INF/plugin.xml')
        package.write(root/'META-INF/pluginIcon.svg', 'META-INF/pluginIcon.svg')
        package.write(project/'나랏말.py', '나랏말.py')
        if (project/'LICENSE').exists():
            package.write(project/'LICENSE', 'META-INF/LICENSE')
        for path in (project/'naratmal').glob('*.py'):
            package.write(path, 'naratmal/' + path.name)
        for path in classes.rglob('*.class'):
            package.write(path, path.relative_to(classes))
        for path in (root.parent/'naratmal').glob('*.han'):
            package.write(path, 'naratmal/' + path.name)
            package.write(path, 'examples/' + path.name)
    with ZipFile(out/f'Naratmal-PyCharm-{version}.zip', 'w', ZIP_DEFLATED) as package:
        package.write(jar, 'naratmal/lib/naratmal.jar')
