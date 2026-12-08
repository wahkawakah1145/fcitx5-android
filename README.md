# fcitx5-android

[Fcitx5](https://github.com/fcitx/fcitx5) input method framework and engines ported to Android.

本 mod 是基于原仓与其 fork **全程** vibe coding 而成，在原仓fork上增加了若干特性

## 本分支新增与优化

- **悬浮键盘修复**：修复切换悬浮/停靠/单手键盘时按键重叠错位问题，并按宽度自适应按键间距。
- **空格键光标优化**：支持单次按下自由上下左右滑动移动光标；拼音组合输入时自动屏蔽上下方向键透传避免候选词消失；光标到达文本最前端/末端时防止误退出输入框。
- **拼音光标点击调节**：拼音输入时可直接点击候选栏左上角拼音文本定位拼音内光标。
- **候选栏与键盘尺寸调节**：支持自定义候选栏高度与字体大小；新增快捷调节弹窗，可实时滑动调整键盘高度、左右边缘空白及底部空白。
- **WebDAV 用户数据同步**：支持配置 WebDAV 服务器并测试连接，上传自动带上设备名称与时间戳，恢复时可从历史副本列表任选还原。
- **Material Design 3 界面与手势**：应用界面升级为 MD3 风格，支持莫奈壁纸动态取色、多套内置色调与 RGB/Hex 手动调色，支持边缘滑动返回与系统预测性返回手势。
- **打字统计与词云**：本地记录每日/累计输入字数与高频词，支持螺旋词云与 TOP 20 排行展示（自动跳过密码输入框）。
- **云编译工作流**：新增仅构建 `arm64-v8a` 架构 APK 的 GitHub Actions 工作流，支持可选编译主包与插件，推送默认自动发布到 Releases。

默认通过 `./gradlew :app:assembleDebug` 等常规命令构建的是带 `.fx` 后缀的 fx 变体（包名 `org.fcitx.fcitx5.android.fx`、界面标题携带 `.fx`、APK 文件名体现 `.fx`、主要输出路径为 `app/build/outputs/apk/fx/<buildType>`，数据目录为 `/Android/data/org.fcitx.fcitx5.android.fx/...`）。同时为了兼容常见脚本，构建后会自动同步一份 APK 到 `app/build/outputs/apk/<buildType>`（不含 `fx/` 这一层）。想要生成与主仓命名一致的 mainline 变体时，可加上 `-PincludeMainlineFlavor=true` 并使用对应的 variant，例如：

```
./gradlew -PincludeMainlineFlavor=true :app:assembleMainlineDebug
./gradlew -PincludeMainlineFlavor=true :app:assembleMainlineRelease
```

mainline 变体会输出无 `.fx` 后缀的包名、应用名、资源以及 APK/日志命名（输出路径为 `app/build/outputs/apk/mainline/<buildType>`，数据目录 `/Android/data/org.fcitx.fcitx5.android/...` 亦跟主仓一致），运行时与 upstream 原仓保持一致；其余构建逻辑与 fx 变体完全相同。
