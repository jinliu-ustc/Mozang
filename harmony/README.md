# 墨藏 · 鸿蒙版 0.4.0

适用于 HarmonyOS 5.0 及以上手机，最低 API 12。这是 DevEco Studio 工程，真机安装需要用自己的华为开发者账号签名。

## 首次装到手机

1. 电脑安装 [DevEco Studio](https://developer.huawei.com/consumer/cn/deveco-studio/)，选择 **Open** 打开解压后的 `harmony` 文件夹，等待工程同步完成。
2. 在手机开发者选项中打开 USB 调试，用数据线连接电脑。只授权自己的电脑，并确认 DevEco Studio 能看到手机。
3. 在 **File → Project Structure → Project → Signing Configs** 登录华为开发者账号，勾选 **Automatically generate signature**，按提示完成签名。确认默认产品使用生成的签名配置。
4. 选中手机和 `entry` 模块，点击 **Run ▶**。安装成功后，直接从桌面打开「墨藏」。后续更新请选择覆盖安装，避免先卸载应用。

如果提示包名已被占用，首次安装前可将 `AppScope/app.json5` 的 `bundleName` 改为自己的唯一包名并重新签名。已有照片时，请保持包名、签名和页面来源不变。[华为真机调试说明](https://developer.huawei.com/consumer/cn/doc/app/agc-help-debug-overview-0000001955332054)

## 批量导入相册照片

进入批量导入后，在系统图库里打开目标相册，选中照片并点「完成」。如果系统提供「全选」可直接使用，否则需要手动多选。每批最多 500 张，超出时请分批导入。原有的相册和文件管理入口仍为每批最多 100 项。

鸿蒙版只读取你在系统选择器中确认的照片。系统相册列表本身不授予整册读取权限，应用无法仅凭相册名称自动导入全部照片。详见[华为相册选择组件说明](https://developer.huawei.com/consumer/cn/doc/harmonyos-Guides/component-guidelines-albumpicker/)与[图库选择选项](https://developer.huawei.com/consumer/cn/doc/harmonyOS-references/arkts-apis-photoaccesshelper-class/)。

## 本地数据

- 应用没有申请联网、全盘读取或受限的图库读取权限。
- 界面文件位于 `entry/src/main/resources/rawfile/index.html`，由 ArkWeb 在本地加载。`https://mozang.invalid/` 用于固定 IndexedDB 数据来源，不会请求该地址。
- 照片副本和封面设置保存在应用内，卸载或清除应用数据后会丢失。请保留手机里的原片。
- 上传 GitHub 前，请移除 DevEco Studio 自动写入 `build-profile.json5` 的本地签名信息，避免提交个人证书、密钥与密码。
