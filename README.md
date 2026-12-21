# 咩咩山谷

安卓单机叠牌三消游戏。每过一关，从随机出现的三只小羊里挑一只带回牧场。

**[下载 1.0.0 签名 APK](https://github.com/serendipitylin0731/yanglegeyang/releases/download/v1.0.0/Meadow-1.0.0.apk)**　·　[全部版本和校验文件](https://github.com/serendipitylin0731/yanglegeyang/releases)

支持 Android 6.0 及以上。安装后即可离线玩，无广告、无登录、无每日次数限制。APK 内置全部皮肤和砖块，无需另外下载素材。

## 开始玩

点亮色砖块，把它放进下方的七格牌槽。移开上层砖块就会露出下层。角落牌堆上的数字表示剩余张数。相同图案凑齐三张会自动消除，第七张正好凑成三张也能继续。

每局开始都有三种道具，各可使用一次。

| 道具 | 用法 |
| --- | --- |
| 移出 | 把牌槽最前面的至多三张放到暂存区，之后可以点回牌槽 |
| 撤回 | 还原上一次取牌，包括刚消掉的一组 |
| 洗牌 | 重排桌面上的图案，牌槽和暂存区保持原样 |

牌槽满了仍可用剩余的撤回或移出来挽救。点设置里的「换一局」会在当前关重新发牌，补满道具，保留羊群。回到牧场或关闭应用会保留当前进度。

### 牌阵与难度

八种基础形状搭配不同的层数、错位、朝向和角落牌堆。相邻两局会避开同一种基础形状。新局先生成合法的取牌顺序，再交织安排三张一组的图案，保证至少存在一条不用道具的通关路线。

| 难度 | 每局牌量 | 单局最多图案种数 |
| --- | ---: | ---: |
| 轻松 | 54 | 7 |
| 渐进（默认） | 72、108、144，之后在 162、180、198 间轮换 | 从 9 逐步增加到 16 |
| 挑战 | 240 | 18 |

难度和砖块选择在新牌局生效。要立即使用新设置，可以从牧场点「换一局」。

### 图鉴和羊群

- **砖块图鉴**有 46 套主题，每套 16 张，共 736 张。可以整套选、跨套混选或全选。勾选的种数超过本局上限时，会从中随机抽取。图鉴底部会显示本局将用几种。
- **皮肤图鉴**有 745 条记录，都能直接预览并设为牧场伙伴。原包中有两条记录使用同一张图，均保留在图鉴里。三个候选会避开同图。
- **我的羊群**只记录通关后亲自领回的羊。奖励页退出重进仍保留原来的三个候选。不同关可以选到同款，小羊会逐只加入草地。点小羊看来自哪一关，点「羊群名册」统计各款数量。
- 图鉴支持名称或编号搜索、左右滑动翻页、点页码跳转。右上角「＋」可以通过系统文件选择器导入自己的图片或 ZIP。

进度、羊群和导入的图片保存在本机。应用没有申请联网权限。更新时直接覆盖安装同一签名的新版 APK，卸载或清除应用数据会清空本机进度。

## 从源码构建

项目使用原生 Java 和 Android Canvas。准备 JDK 17、Python 3.8 或以上、Android SDK Platform 35、Build Tools 35.0.0，设置 `JAVA_HOME` 和 `ANDROID_HOME`。首次运行 Gradle 需要可用的依赖缓存或网络。

仓库只跟踪源码、构建工具、主题文字和测试。将有使用权且与下面结构匹配的 `skin.zip` 和 `block.zip` 放到项目根目录下的 `inputs/`，无需解压。

- `skin.zip` 包含 `skin/编号名称.png`，例如 `skin/0普通羊.png`。
- `block.zip` 包含 `block/theme编号/`，每套有 `block_1.png` 至 `block_16.png`，并提供共用的 `block_bg.png` 和 `blackMask.png`。主题编号和搜索别名见 [tools/tiles.txt](tools/tiles.txt)。

在 Linux 或 WSL 的项目根目录运行以下命令。

```sh
python3 tools/bundle.py inputs
python3 tools/sounds.py
./gradlew :app:assembleDebug
```

生成的调试版位于 `app/build/outputs/apk/debug/app-debug.apk`，包名带 `.debug`，与正式版分开存档。资源脚本会生成内置图鉴、索引、启动图标和短音效。缺少可选的背景、图标或字体时，应用使用内置渐变背景和系统字形。

### 测试

```sh
tools/test.sh 50000
./gradlew :app:lintDebug
tools/device-test.sh emulator-5554
```

第一条只需 JDK，验证遮挡、可解性、道具、存档和奖励。最后一条请指定专用模拟器的实际序列号。脚本会清空该模拟器上的 `com.cloudmeadow.game.debug` 数据，分进程测试通关、领奖、恢复、全量图片解码、图片导入和羊群翻页。界面测试使用 1.0.0 对应的图鉴数据。

### 生成签名安装包

用自己的 PKCS#12 密钥，别名为 `meadow`。在本机的 `.signing/` 下放置 `meadow.p12` 和仅包含密钥口令的 `password` 文件，或用 `MEADOW_SIGNING_DIR` 指定私有目录。请限制目录和文件权限，妥善备份，勿上传密钥和口令。

```sh
tools/release.sh
python3 tools/bundle.py inputs --verify-apk dist/Meadow-1.0.0.apk
(cd dist && sha256sum -c Meadow-1.0.0.apk.sha256)
```

构建脚本会对齐并签名 APK，校验签名、检查权限并生成 SHA-256 校验文件。第二条命令会逐项比对 APK 内的皮肤、砖块、公共底板、遮罩和索引与原始素材包是否一致。

## 素材说明

这是独立的个人项目。皮肤、砖块及其他素材归各自权利人所有，使用或再分发时请自行确认授权范围。发布版的辅助图标来自 [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji)，标题使用 [站酷快乐体](https://github.com/google/fonts/tree/main/ofl/zcoolkuaile)。相应许可文本随 APK 提供，可在「设置 → 素材管理 → 素材来源」查看。
