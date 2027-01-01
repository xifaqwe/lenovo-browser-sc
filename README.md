# ASH 搜狗输入法定制版（浏览器增强层）

联想 TB223FC / 搜狗输入法航智云定制版的修改源码。项目只开源自己编写的修改层代码和资源，不包含搜狗原版 APK、原版资源及私有签名密钥。

作者：**诉词**  
开源仓库：<https://github.com/xifaqwe>

## 功能

- 连续输入 10 个感叹号打开内置浏览器
- 可配置 26 键字母口令进入浏览器（设置页里修改，默认 `ashdakai`）
- 内置 WebView 浏览器：离线拼音输入、候选词、光标与选区、回车提交
- 剪贴板：系统剪贴板互通、最近 20 条历史、复制 / 剪切 / 粘贴 / 全选
- 首次进入浏览器显示仿 ColorOS「一切准备就绪」启动动画，可重置
- 设置页：启动动画、无图模式、桌面版网站、日志悬浮窗、代理设置、清除缓存 / Cookie / 网站数据
- 浏览器代理：仅 WebView 走本机代理，节点来自本地 `assets/nodes.json`，不写死订阅链接
- 悬浮窗启动失败 2 秒后自动回退到 APK 浏览器页面
- 关于作者：诉词 / 开源仓库：github.com/xifaqwe

## 目录

```text
src/     修改层 Java 源码（输入法钩子、WebView 浏览器、离线键盘、代理管理、启动动画等）
assets/  input_hook.js、离线拼音词库、头像、开源许可文本、示例节点配置
tools/   Patch.java（搜狗键盘事件钩子）、Signer/Verify、打包脚本参考
```

## 构建说明

本仓库只包含修改层代码，不提供搜狗原版 APK。

需要准备：

1. 自己合法获取的搜狗输入法航智云定制版原包 `orig.apk`
2. JDK 17、Android SDK `android.jar` / `api26.jar`、`dx`、`apksig` 和 AndroidX WebKit 1.4.0
3. 自己的签名 keystore（不要提交到仓库）

流程概览：

1. 用 `tools/Patch.java` 对原包的 `classes7.dex` 注入键盘事件钩子，输出 `out7.dex`
2. 修改原包清单，注册 `com.sohu.inputmethod.sogou.BangBrowser`
3. 用 `android.jar`、`api26.jar` 和 AndroidX WebKit 编译 `src/*.java`，用 `dx` 合并为 `classes8.dex`
4. 复制 `assets/nodes.example.json` 为 `assets/nodes.json`，填入自己的节点（或留空）
5. 把 `assets/`、`classes8.dex` 和可选的本机代理二进制打进 APK，用 `tools/Signer.java` 签名

代理组件可选，使用官方 sing-box v1.12.25 Android ARM 32 位版本，对应许可见 `assets/sing-box-LICENSE.txt`。不放代理二进制时浏览器仍可使用，只是代理功能不可用。

## 安全说明

仓库不包含：

- 代理节点地址、UUID、密码或订阅链接
- 签名证书与密码
- 搜狗原版 APK
- 任何 Magisk / 面具相关内容

请把自己的 `assets/nodes.json`、`key.p12` 和 `orig.apk` 保留在本地，不要提交。

## 第三方资源

- 拼音词库基于 pypinyin 与结巴分词词频生成，许可见 `assets/py4-notices.txt`
- AndroidX WebKit 使用 Apache-2.0 协议
- sing-box 使用 GPLv3，许可文本见 `assets/sing-box-LICENSE.txt`

## License

修改层代码使用 MIT License，见 `LICENSE`。
