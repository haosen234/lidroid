# LiDroid

> **可以直接调用系统内核的 Linux 环境** —— 安卓手机上的轻量终端 App（v0.1 测试版 / build7）

无需 root、无需虚拟机、无需 proot，直接使用安卓系统自带的 Linux 内核和 `/system/bin/sh` 执行 Linux 命令。

---

## 📦 基本信息

| 项目 | 内容 |
| --- | --- |
| 应用名 | LiDroid |
| 包名 | `com.xjw.lidroid` |
| 版本 | `0.1` 测试版（build7，versionCode 7） |
| 运行环境 | Android 8.0+（API 26）；纯 Java 实现，不带原生库，任意 ABI 可装（arm64 真机实测） |
| APK 大小 | 20,955 字节（约 21 KB） |
| 权限 | 仅 `INTERNET`（用于网络命令测试） |

---

## ✨ 功能特性

- **调用系统内核**：每条命令交给系统自带的 `/system/bin/sh -c "命令"` 执行（等价 `popen`），stdout + stderr 一起读回显示
- **一条命令一个进程**：不常驻 shell；子进程 stdin 立即关闭，`cat` 之类不会卡死
- **自己管理当前目录**：`cd`、`cd ~`、`cd 路径`、`cd ..` 都由 App 处理
- **家目录提示符**：`~` 或 `~/xxx`，例如 `~ $ ls`
- **ANSI 彩色输出**：支持 `\033[1;32m` 这类基础 SGR 颜色（0、1、22、30–37、39、90–97）
- **内置命令**：`clear` / `cls` 清屏；`exit` / `quit` / `logout` 只显示提示，不退出 App
- **错误看得见**：非 0 退出码显示 `(退出码 N)`，大于 128 还会说明信号（如 `159 → SIGSYS`）
- **防卡死保护**：输出区最多保留 120,000 字符，单条命令最多读 400,000 字符
- **开箱即用**：首次启动在 `~`（`files/home`）放入 3 个示例文件：`readme.txt`、`hello.txt`、`notes/todo.txt`；并自动运行一次 `uname -a`

---

## 🖥️ 界面

| 区域 | 内容 |
| --- | --- |
| 顶部栏 | `LiDroid 0.1` 标题 + 「复制日志」「清屏」按钮 |
| 中间 | 深色终端输出区（等宽字体、自动滚到底部） |
| 底部 | 命令输入框（提示「输入命令，例如 ls」）+ 「运行」按钮 |

---

## 🚀 试试这些命令

```bash
ls                  # 看看当前目录有什么
cat readme.txt      # 看示例文件
cat hello.txt
echo 你好           # 打印文字
mkdir test && cd test
pwd
uname -a            # 看系统内核信息
clear               # 清屏
```

---

## ✅ 能做什么 / ❌ 不能做什么

- **能跑**：`ls`、`cat`、`echo`、`mkdir`、`rm`、`cp`、`mv`、`grep`、`ps`、`uname -a`、`pwd`、`date`、`df` 等非交互命令
- **不能跑**：`vi`、`top` 等全屏交互程序（需要伪终端 PTY，以后版本再做）
- **限制**：没有 root，不安装 Alpine / Ubuntu，不用 proot，只调用安卓系统自带的 `sh`

---

## 📁 仓库目录结构

```
.
├─ app/
│  ├─ AndroidManifest.xml
│  ├─ res/
│  │  ├─ drawable/ic_launcher.xml
│  │  └─ values/strings.xml
│  └─ src/com/xjw/lidroid/MainActivity.java
├─ build.sh
├─ .gitignore
└─ README.md
```

> `lidroid.keystore`（测试签名密钥）和 `LiDroid-0.1-test.apk`（构建产物）已经写进 `.gitignore`，不存入仓库；APK 通过聊天单独发。

---

## 🔨 构建

需要：JDK 17、Android SDK（android-34 平台 + build-tools）、Linux / bash 环境。

```bash
JAVA_HOME=/path/to/jdk17 LIDROID_SDK=/path/to/android-sdk bash build.sh
```

- 脚本默认的 JDK / SDK 路径是云电脑上的，在自己电脑上跑时用环境变量 `JAVA_HOME`、`LIDROID_SDK` 指过去（脚本从 `$LIDROID_SDK/bt/android-14` 找 aapt2 等工具）
- 克隆下来没有 `app/assets` 也没关系，脚本会自动创建
- 产物：`LiDroid-0.1-test.apk`（versionCode 7，versionName 0.1）
- 首次构建若没有 `lidroid.keystore`，会自动生成一个测试签名

---

## 📝 开发记录

| 版本 | 改动 |
| --- | --- |
| **build7** | 修「输入 `ls` 没输出」：`~` 是空目录时 toybox `ls` 什么都不打印；首次启动放入示例文件，空输出时给更准确提示 |
| **build6** | 改用 `/system/bin/sh -c` 一条命令一个进程，删掉内置 busybox 和常驻 shell |
| **build5** | busybox 必须通过名为 `busybox` 的软链运行（它靠 argv[0] 判断命令） |
| **build4** | 加入 `~` 提示符、`cd`、ANSI 颜色 |
| **build3** | 换成 Alpine musl 静态 busybox（glibc 版被安卓 seccomp 以 SIGSYS / 159 杀掉） |
| **build2** | busybox 改从 nativeLibraryDir 执行，加诊断信息和「复制日志」按钮 |
| **build1** | 从零重写的最小测试版 |

---

## ⚠️ 安装提醒

> v0.1 用的是新生成的测试签名。手机上如果还装着旧版 LiDroid（1.x），要先卸载旧版再安装 v0.1，不能直接覆盖升级。
