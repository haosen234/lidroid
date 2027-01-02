package com.xjw.lidroid;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * LiDroid v0.1 测试版
 *
 * 执行方式和用户自己写的那份 C++ 小程序一致：每条命令交给
 * /system/bin/sh -c "<命令>" 去跑（等价于 popen），输出一次性读回来。
 * 不常驻 shell、不内置外来 busybox，绕开 seccomp / applet not found 那一堆坑。
 * 当前目录由 App 自己记着（对应他代码里的 chdir + ~ 替换）。
 */
public class MainActivity extends Activity {
    private static final String VERSION = "0.1";
    private static final String BUILD_TAG = "build7";
    private static final String SH = "/system/bin/sh";
    private static final int MAX_OUTPUT_CHARS = 120000;
    private static final int MAX_READ_CHARS = 400000;

    private static final int C_DEFAULT = -1;
    private static final int C_CYAN = Color.parseColor("#56D9D9");
    private static final int C_GREEN = Color.parseColor("#7CFFB2");
    private static final int C_RED = Color.parseColor("#FF7B72");
    private static final int C_YELLOW = Color.parseColor("#E8C15A");
    private static final int C_GRAY = Color.parseColor("#7A8C82");

    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView output;
    private ScrollView scroll;
    private EditText input;
    private Button runButton;

    private File homeDir;
    private File cwd;
    private volatile boolean running = false;

    private final SpannableStringBuilder doc = new SpannableStringBuilder();
    private int ansiFg = C_DEFAULT;
    private boolean ansiBold = false;
    private String ansiPending = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0B0F0E"));
        getWindow().setNavigationBarColor(Color.parseColor("#0B0F0E"));

        homeDir = new File(getFilesDir(), "home");
        if (!homeDir.exists()) {
            homeDir.mkdirs();
        }
        new File(getFilesDir(), "tmp").mkdirs();
        cwd = homeDir;
        seedHome();

        buildUi();
        appendLine("LiDroid " + VERSION + " 测试版（" + BUILD_TAG + "）", C_GREEN, true);
        appendLine("执行方式：/system/bin/sh -c（和你那份 popen 的小程序一样）", C_GRAY, false);
        appendLine("v0.1 只支持非交互命令；vi、top 等全屏程序以后再支持。", C_GRAY, false);
        appendLine("[诊断] sh=" + SH + " 存在=" + new File(SH).exists()
                + " 可执行=" + new File(SH).canExecute(), C_GRAY, false);
        appendLine("[诊断] HOME=" + homeDir.getAbsolutePath(), C_GRAY, false);
        appendPlain("\n");

        submitCommand("uname -a");
    }

    /** 第一次启动时给 ~ 目录放几个示例文件，不然 ls 在空目录里什么都不显示。 */
    private void seedHome() {
        try {
            File readme = new File(homeDir, "readme.txt");
            if (!readme.exists()) {
                writeText(readme, "LiDroid v0.1 测试版\n"
                        + "\n"
                        + "常用命令：\n"
                        + "  ls          看看当前目录里有什么\n"
                        + "  cat 文件名   看文件内容\n"
                        + "  echo 文字    打印文字\n"
                        + "  mkdir 目录   新建目录\n"
                        + "  cd 目录      进入目录（cd ~ 回到这里）\n"
                        + "  pwd         看当前路径\n"
                        + "  uname -a    看内核信息\n"
                        + "  clear       清屏\n");
            }
            File hello = new File(homeDir, "hello.txt");
            if (!hello.exists()) {
                writeText(hello, "你好，小酒窝！\n这是 LiDroid 的 ~ 目录，你可以在这里建文件、删文件。\n");
            }
            File notes = new File(homeDir, "notes");
            if (!notes.exists()) {
                notes.mkdirs();
            }
            File todo = new File(notes, "todo.txt");
            if (!todo.exists()) {
                writeText(todo, "1. 试试 ls\n2. 试试 cat readme.txt\n3. 试试 mkdir test 然后 cd test\n");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void writeText(File file, String text) throws IOException {
        java.io.FileOutputStream out = new java.io.FileOutputStream(file);
        try {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } finally {
            try { out.close(); } catch (IOException ignored) { }
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#070B0A"));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Color.parseColor("#101815"));
        header.setPadding(dp(12), dp(8), dp(8), dp(8));

        TextView title = new TextView(this);
        title.setText("LiDroid " + VERSION);
        title.setTextColor(C_GREEN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setSingleLine(true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button copyButton = makeButton("复制日志", false);
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyLog();
            }
        });
        LinearLayout.LayoutParams copyParams =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        copyParams.leftMargin = dp(6);
        header.addView(copyButton, copyParams);

        Button clearButton = makeButton("清屏", false);
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearScreen();
            }
        });
        LinearLayout.LayoutParams clearParams =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        clearParams.leftMargin = dp(6);
        header.addView(clearButton, clearParams);

        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#050807"));

        output = new TextView(this);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        output.setTextColor(Color.parseColor("#D5FFE4"));
        output.setPadding(dp(12), dp(10), dp(12), dp(12));
        output.setLineSpacing(0, 1.12f);
        output.setText("");
        scroll.addView(output, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackgroundColor(Color.parseColor("#101815"));
        inputRow.setPadding(dp(8), dp(8), dp(8), dp(8));

        input = new EditText(this);
        input.setHint("输入命令，例如 ls");
        input.setHintTextColor(Color.parseColor("#5E7A6A"));
        input.setTextColor(Color.parseColor("#E8FFF1"));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTypeface(Typeface.MONOSPACE);
        input.setSingleLine(true);
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(makeInputBackground());
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    onRunClicked();
                    return true;
                }
                return false;
            }
        });
        inputRow.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        runButton = makeButton("运行", true);
        runButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRunClicked();
            }
        });
        LinearLayout.LayoutParams runParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        runParams.leftMargin = dp(8);
        inputRow.addView(runButton, runParams);
        root.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private GradientDrawable makeInputBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#0B1410"));
        bg.setStroke(dp(1), Color.parseColor("#294436"));
        bg.setCornerRadius(dp(6));
        return bg;
    }

    private Button makeButton(String text, boolean accent) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(6));
        if (accent) {
            bg.setColor(C_GREEN);
            button.setTextColor(Color.parseColor("#06120B"));
        } else {
            bg.setColor(Color.parseColor("#1A2A22"));
            button.setTextColor(Color.parseColor("#B9E8CD"));
        }
        button.setBackground(bg);
        return button;
    }

    // ---------------- 提示符：你代码里的 ~ 替换 ----------------

    private String displayPath() {
        String abs = cwd.getAbsolutePath();
        String home = homeDir.getAbsolutePath();
        if (abs.equals(home)) {
            return "~";
        }
        if (abs.startsWith(home + "/")) {
            return "~" + abs.substring(home.length());
        }
        return abs;
    }

    private void appendPrompt(String command) {
        appendStyled(displayPath(), C_CYAN, true);
        appendStyled(" $ ", C_GREEN, true);
        appendPlain(command + "\n");
    }

    // ---------------- 命令派发 ----------------

    private void onRunClicked() {
        String command = input.getText() == null ? "" : input.getText().toString().trim();
        if (command.length() == 0) {
            if (!running) {
                appendPrompt("");
            }
            return;
        }
        submitCommand(command);
    }

    private void submitCommand(String command) {
        input.setText("");

        if (command.equals("clear") || command.equals("cls")) {
            clearScreen();
            return;
        }

        appendPrompt(command);

        if (command.equals("exit") || command.equals("quit") || command.equals("logout")) {
            appendLine("拜拜～（v0.1 里按返回键才真正退出 App）", C_GREEN, false);
            return;
        }

        if (command.equals("cd") || command.startsWith("cd ")) {
            doCd(command);
            return;
        }

        if (running) {
            appendLine("[上一条命令还在跑，等它结束再发]", C_YELLOW, false);
            return;
        }
        running = true;
        runButton.setEnabled(false);
        runButton.setText("运行中");
        final String cmd = command;
        new Thread(new Runnable() {
            @Override
            public void run() {
                exec(cmd);
            }
        }, "lidroid-exec").start();
    }

    /** 和你代码里的 cd 分支一样：App 自己换工作目录。 */
    private void doCd(String command) {
        String target = command.length() <= 2 ? "" : command.substring(2).trim();
        if (target.length() >= 2
                && ((target.startsWith("\"") && target.endsWith("\""))
                || (target.startsWith("'") && target.endsWith("'")))) {
            target = target.substring(1, target.length() - 1).trim();
        }

        if (target.length() == 0 || target.equals("~")) {
            cwd = homeDir;
            return;
        }
        String expanded = target.startsWith("~")
                ? homeDir.getAbsolutePath() + target.substring(1)
                : target;
        File f = new File(expanded);
        if (!f.isAbsolute()) {
            f = new File(cwd, expanded);
        }
        File canonical;
        try {
            canonical = f.getCanonicalFile();
        } catch (IOException e) {
            canonical = f.getAbsoluteFile();
        }
        if (canonical.isDirectory()) {
            cwd = canonical;
        } else {
            appendLine("cd: 找不到目录: " + target, C_RED, false);
        }
    }

    // ---------------- 执行：sh -c，一条命令一个进程 ----------------

    private void exec(String command) {
        StringBuilder out = new StringBuilder();
        int code = -1;
        String failure = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(SH, "-c", command);
            pb.directory(cwd);
            pb.redirectErrorStream(true);   // 你的 popen 只读 stdout，这里 stderr 也一起收
            Map<String, String> env = pb.environment();
            env.put("HOME", homeDir.getAbsolutePath());
            env.put("PWD", cwd.getAbsolutePath());
            env.put("PATH", "/system/bin:/system/xbin:/vendor/bin:/product/bin:/sbin");
            env.put("TMPDIR", new File(getFilesDir(), "tmp").getAbsolutePath());
            env.put("TERM", "dumb");
            env.put("LANG", "C");

            Process p = pb.start();
            try {
                p.getOutputStream().close();   // 关掉子进程的 stdin，免得 cat 之类卡死等输入
            } catch (IOException ignored) {
            }
            InputStreamReader reader = new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8);
            char[] buffer = new char[4096];
            int n;
            while ((n = reader.read(buffer)) != -1) {
                out.append(buffer, 0, n);
                if (out.length() > MAX_READ_CHARS) {
                    p.destroy();   // 输出太长了，收完就停，别把管道堵死
                    break;
                }
            }
            code = p.waitFor();
        } catch (Throwable t) {
            failure = t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : ": " + t.getMessage());
        }

        final String text = out.toString();
        final int exitCode = code;
        final String error = failure;
        ui.post(new Runnable() {
            @Override
            public void run() {
                running = false;
                runButton.setEnabled(true);
                runButton.setText("运行");
                if (error != null) {
                    appendLine("[执行失败] " + error, C_RED, false);
                    return;
                }
                if (text.length() > 0) {
                    appendShellChunk(text.replace("\r\n", "\n"));
                    if (!text.endsWith("\n")) {
                        appendPlain("\n");
                    }
                } else if (isLs(command)) {
                    appendLine("(这条命令跑成功了，但目录是空的：这里一个文件都没有，所以 ls 没东西可列)", C_GRAY, false);
                } else {
                    appendLine("(这条命令没有输出)", C_GRAY, false);
                }
                if (exitCode != 0) {
                    appendLine("(退出码 " + exitCode + describeSignal(exitCode) + ")", C_GRAY, false);
                }
            }
        });
    }

    private static boolean isLs(String command) {
        String c = command.trim();
        return c.equals("ls") || c.startsWith("ls ") || c.startsWith("ls\t");
    }

    private static String describeSignal(int code) {
        if (code > 128 && code < 160) {
            int sig = code - 128;
            if (sig == 31) {
                return "，SIGSYS：被安卓 seccomp 拦掉了系统调用";
            }
            return "，信号 " + sig;
        }
        return "";
    }

    // ---------------- ANSI 颜色 ----------------

    private static int basicColor(int index, boolean bold) {
        switch (index) {
            case 0: return Color.parseColor("#101010");
            case 1: return Color.parseColor(bold ? "#FF8A80" : "#E05555");
            case 2: return Color.parseColor("#7CFFB2");
            case 3: return Color.parseColor("#E8C15A");
            case 4: return Color.parseColor(bold ? "#8FC7FF" : "#6AA9FF");
            case 5: return Color.parseColor("#D98CFF");
            case 6: return Color.parseColor("#56D9D9");
            case 7: return Color.parseColor("#E8FFF1");
            default: return C_DEFAULT;
        }
    }

    private void applySgr(String params) {
        if (params.length() == 0) {
            ansiFg = C_DEFAULT;
            ansiBold = false;
            return;
        }
        for (String raw : params.split(";")) {
            if (raw.length() == 0) {
                ansiFg = C_DEFAULT;
                ansiBold = false;
                continue;
            }
            int code;
            try {
                code = Integer.parseInt(raw.trim());
            } catch (NumberFormatException e) {
                continue;
            }
            if (code == 0) {
                ansiFg = C_DEFAULT;
                ansiBold = false;
            } else if (code == 1) {
                ansiBold = true;
            } else if (code == 22) {
                ansiBold = false;
            } else if (code >= 30 && code <= 37) {
                ansiFg = basicColor(code - 30, ansiBold);
            } else if (code == 39) {
                ansiFg = C_DEFAULT;
            } else if (code >= 90 && code <= 97) {
                ansiFg = basicColor(code - 90, true);
            }
        }
    }

    private void appendShellChunk(String chunk) {
        String buf = ansiPending + chunk;
        ansiPending = "";
        int i = 0;
        while (i < buf.length()) {
            char c = buf.charAt(i);
            if (c == 27) {
                if (i + 1 >= buf.length()) {
                    ansiPending = buf.substring(i);
                    return;
                }
                if (buf.charAt(i + 1) != '[') {
                    i += 2;
                    continue;
                }
                int j = i + 2;
                while (j < buf.length() && !(buf.charAt(j) >= '@' && buf.charAt(j) <= '~')) {
                    j++;
                }
                if (j >= buf.length()) {
                    ansiPending = buf.substring(i);
                    return;
                }
                if (buf.charAt(j) == 'm') {
                    applySgr(buf.substring(i + 2, j));
                }
                i = j + 1;
            } else {
                int j = i;
                while (j < buf.length() && buf.charAt(j) != 27) {
                    j++;
                }
                appendStyled(buf.substring(i, j), ansiFg, ansiBold);
                i = j;
            }
        }
    }

    // ---------------- 输出区 ----------------

    private void appendStyled(String text, int color, boolean bold) {
        if (text == null || text.length() == 0) {
            return;
        }
        int start = doc.length();
        doc.append(text);
        if (color != C_DEFAULT) {
            doc.setSpan(new ForegroundColorSpan(color), start, doc.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (doc.length() > MAX_OUTPUT_CHARS) {
            int cut = doc.length() - MAX_OUTPUT_CHARS + 20000;
            if (cut > 0 && cut < doc.length()) {
                doc.delete(0, cut);
            }
        }
        output.setText(doc);
        autoScroll();
    }

    private void appendPlain(String text) {
        appendStyled(text, C_DEFAULT, false);
    }

    private void appendLine(String text, int color, boolean bold) {
        appendStyled(text + "\n", color, bold);
    }

    private void autoScroll() {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void clearScreen() {
        doc.clear();
        ansiPending = "";
        output.setText("");
    }

    private void copyLog() {
        String text = output.getText().toString();
        if (text.length() == 0) {
            Toast.makeText(this, "日志是空的", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("LiDroid 日志", text));
            Toast.makeText(this, "日志已复制，粘贴到聊天里发我", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "复制失败：" + t, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}
