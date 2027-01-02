# 学习机输入法内置浏览器

给联想 TB223FC 学习机上的搜狗输入法航智云定制版加的一套东西。连点 10 个感叹号，或者用 26 键键盘敲一串自己设的字母口令，就能打开内置浏览器。

仓库里只放修改层源码和资源。搜狗原版 APK、签名密钥和真实代理节点都没有带，需要的话自己准备。

作者：诉词  

## 功能

- 感叹号十连点、26 键字母口令两种启动方式，口令在浏览器设置里改
- 自带的 WebView 浏览器，地址栏和网页输入框都用内置键盘
- 离线拼音输入、候选词，支持光标移动、扩展选区、回车提交
- 剪贴板历史、复制、剪切、粘贴、全选，和系统剪贴板互通
- 第一次打开浏览器有启动动画，之后不出现，设置里能重置
- 设置页里有首屏动画、无图模式、桌面版网站、日志开关、代理入口，以及清缓存、清 Cookie、清网站数据
- 浏览器代理只作用于 WebView，节点走本地配置，不接管系统其他应用
- 浏览器页面起不来时先尝试悬浮窗，2 秒还没真正显示就回到 Activity 页面

## 编译

自己的环境要准备这些：

- 搜狗输入法航智云定制版原包，改名 `orig.apk` 放到根目录
- JDK 17
- Android SDK，`android.jar`、`api26.jar`
- `dx`、`apksig`
- AndroidX WebKit 1.4.0
- 自己的签名 keystore

大致步骤：

1. `tools/Patch.java` 从原包 `classes7.dex` 给 `Leya` 键盘事件类注入钩子，得到 `out7.dex`
2. 改原包 AndroidManifest，注册 `com.sohu.inputmethod.sogou.BangBrowser`
3. 编译 `src/*.java`，用 `dx` 生成 `classes8.dex`
4. 复制 `assets/nodes.example.json` 为 `assets/nodes.json`，把自己的节点填进去；不填也能编译，只是代理连不上
5. 按原 ZIP 结构替换 `classes7.dex`、`AndroidManifest.xml`，加 `classes8.dex` 和 `assets/` 里的东西
6. 用 `tools/Signer.java` 签 v1 + v2

代理内核是可选的，用的官方 sing-box v1.12.25 的 Android ARM 32 位版本，许可在 `assets/sing-box-LICENSE.txt`。

## 目录

- `src/`：修改层 Java 代码
- `assets/`：`input_hook.js`、拼音词库、头像、许可和节点示例
- `tools/`：键盘 Hook 注入、打包和签名参考代码
- `.github/workflows/build.yml`：推送后自动编译 Java 并生成 DEX

## 其他

拼音词库是从 pypinyin 和结巴分词的词频整理出来的，许可见 `assets/py4-notices.txt`。

修改层代码用 MIT License，见 `LICENSE`。搜狗原版 APK 和资源不在此仓库内。
