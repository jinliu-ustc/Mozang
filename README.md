<p align="center">
  <img src="web/icon.png" width="104" height="104" alt="墨藏的金色山月图标">
</p>
<h1 align="center">墨藏 · Mozang</h1>
<p align="center">
  把喜欢的照片装进画框，按自己的顺序摆放。<br>
  <em>An offline photo gallery with custom framing and drag-and-drop sorting.</em>
</p>
<p align="center">
  <a href="android/README.md">Android</a> ·
  <a href="harmony/README.md">HarmonyOS</a> ·
  <a href="CHANGELOG.md">版本记录</a>
</p>

墨藏是一款离线相册。首页是一面可以一直向下浏览的黑金照片墙，每行两张。你可以把一张横向风景照中的山峰选作竖版封面，点开相框时仍能看见完整的山脉。

## 先试一试

下载并解压源码，用浏览器打开 [web/index.html](web/index.html)。点击「添加照片」，选两三张本地图片试试。无需注册，也无需启动服务器。首次打开时的山月插画是界面装饰，画廊中没有预置照片。

| 操作 | 用法 |
| --- | --- |
| 调整封面 | 点开照片，选择「调整封面」。拖动、双指缩放或使用滑杆取景，保存为 4∶5 封面 |
| 排列照片 | 长按相框约 0.4 秒，浮起后拖动，松手保存。拖到屏幕上、下边缘可跨屏移动 |
| 看大图 | 双击或双指缩放。还原到初始倍率后，左右滑动切换照片 |
| 批量导入 | Android 版点「添加 → 导入整个相册」，选择相册或照片所在的文件夹，核对张数后确认 |
| 移除照片 | 在大图右上角点击垃圾桶并确认。只移除应用内的副本和封面，保留手机原图 |

## 选择版本

| 版本 | 如何运行 | 当前状态 |
| --- | --- | --- |
| [Android](android/README.md) | 在 Android Studio 打开 `android/`，保留同级 `web/` 目录 | v0.4 已编译并校验 APK 签名。整册读取逻辑通过模拟测试 |
| [HarmonyOS](harmony/README.md) | 用 DevEco Studio 打开 `harmony/`，在本机配置签名 | 提供 API 12 工程。通过静态检查，尚未编译 HAP 或在真机验证 |
| [Web](web/index.html) | 下载到本机后，用支持 IndexedDB 的浏览器打开 | 单文件界面。支持目录选择的浏览器可按文件夹导入 |

三个版本使用同一套界面，各自保存数据。Android 的相册列表只包含系统授权访问的本地图片分组，云端相册或智能分组可能不会出现。鸿蒙工程通过系统图库批量选图。网页版本的目录导入只处理所选目录中的图片，不进入子目录。

## 照片与隐私

- 应用不申请联网权限。Android 版仅在选择「查看相册」时请求相应的图片或存储读取权限。也可以只授权一个文件夹。
- 照片副本、封面和排列顺序保存在本机的 IndexedDB 中。导入是一次性复制，再次导入同一个相册可能产生重复副本。
- 墨藏没有云备份或额外的相册加密功能。请保留原片，卸载应用、清除应用数据或清理浏览器站点数据会删除对应版本的本地收藏。

## 开发与测试

[共用界面](web/index.html) 负责照片墙、手势和本地存储。Android 通过 WebView 加载它，鸿蒙通过 ArkWeb 加载它。相册和文件选择由各平台处理。Android 构建时自动读取 `web/`，修改共用界面或图标后，在仓库根目录运行 `python sync_harmony.py` 更新鸿蒙工程中的副本。

浏览器回归测试使用 Node.js、Playwright 和临时生成的测试图片。在仓库根目录运行以下命令。

```sh
npm install --no-save playwright
npx playwright install chromium
node tests/gallery.cjs
node tests/reorder.cjs
node tests/album.cjs
```

测试覆盖 100 张照片的连续滚动、封面取景、旧版数据迁移、跨屏排序、批量导入和中途停止。系统权限弹窗和不同厂商的图库行为仍需在真机上验证。

## 资源说明

图标源文件为 [icon.svg](web/icon.svg)。界面标题字形由 Noto Serif CJK SC 转为轮廓。Gradle Wrapper 的[许可](android/gradle/wrapper/LICENSE.txt)和[声明](android/gradle/wrapper/NOTICE.txt)随构建工具一同保留。
