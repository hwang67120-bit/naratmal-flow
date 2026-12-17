package dev.naratmal;

import com.intellij.util.PathUtil;
import java.util.ArrayList;
import java.util.List;

final class HanRuntime {
    // Load the matching modules from this plugin's JAR without installing into the project.
    private static final String START =
        "import sys,runpy;sys.path.insert(0,sys.argv.pop(1));" +
        "runpy.run_module(sys.argv.pop(1),run_name='__main__',alter_sys=True)";

    static List<String> command(String python, String module, String... args) {
        var cmd = new ArrayList<>(List.of(python, "-I", "-B", "-X", "utf8", "-u", "-c",
            START, PathUtil.getJarPathForClass(HanRuntime.class), module));
        cmd.addAll(List.of(args));
        return cmd;
    }
}
