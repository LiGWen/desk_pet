# 3D 输入法桌宠 · DeskPet

> 一只住在桌面上、会跟着你打字拍爪子的 **3D 团子**。纯 Java 编写，不联网、不记录输入内容。

![DeskPet 宣传封面](media/cover.png)

**[观看宣传片（1080×1920 · 48s）](media/DeskPet-抖音宣传片-1080x1920.mp4)** · **[下载 v1.0.0 安装包](releases/v1.0.0/DeskPet-Setup-1.0.0.exe)** · **[产品介绍](docs/产品介绍.md)** · **[使用说明](docs/使用说明.md)**

---

## 目录

- [项目简介](#项目简介)
- [功能亮点](#功能亮点)
- [画面预览](#画面预览)
- [宣传片](#宣传片)
- [快速开始](#快速开始)
- [文档导航](#文档导航)
- [版本发布](#版本发布)
- [目录结构](#目录结构)
- [扩展与共创](#扩展与共创)
- [隐私与安全](#隐私与安全)
- [联系与反馈](#联系与反馈)

---

## 项目简介

DeskPet 是一个 **Windows 桌面宠物**：一只 Q 版二头身的立体团子常驻桌面，跟着你的打字节奏拍爪子、冒气泡、放技能。
它不只卖萌，也顺手看你的输入法状态、今日按键数、连击、手速档位和下班时间。

- **零依赖运行**：安装包内置精简 JRE，不用装 Java；默认装到当前用户目录，不需要管理员权限。
- **真实 3D**：自研软件光栅化管线（椭球 / 胶囊 / 圆环 / 星形建模 + Lambert / 高光 / 轮廓光 + 2× 超采样 + 卡通描边），
  可拖拽旋转、滚轮缩放、脚底锚定。
- **打字有反馈**：五档手速「悠闲 / 轻快 / 起飞 / 疾风 / 超神」，表情、粒子、光环随速度升级。
- **12 款原创团子**：奶油、薄荷、蜜桃、墨墨、星夜、金桂，以及小八、图图、布布、一二、噜噜、噜妹，随等级解锁。
- **纯本地、重隐私**：全局键盘钩子 **只统计按键次数与节奏**，不取键值、不写日志、不联网；所有数据只存在本机。
- **可扩展**：配置文件、命令行参数、自定义 PNG / GIF 素材、源码开放，欢迎一起把它养大。

## 功能亮点

| 模块 | 说明 |
| --- | --- |
| 3D 团子 | 12 款皮肤，大眼睛 + 卡通描边；0.6× ~ 2.0× 缩放；右键拖拽旋转，8 秒后自动回正 |
| 互动技能 | 转圈圈 / 蹦蹦高 / 爱心发射 / 星星魔法 / 滚来滚去，双击团子或右键菜单触发 |
| 五档手速 | 80 / 160 / 240 / 320 键/分 逐档进入，4 秒滑窗 + 退出迟滞；档 5 每 26 键自动放技能 |
| 输入法感知 | 状态条显示中 / 英徽标、键帽、今日按键数、等级经验、连击 ×N、每分钟键数、五段手速条 |
| 成长解锁 | 12 级经验、图鉴换装；未解锁卡片提示「还差多少经验（约多少次按键）」 |
| 贴心功能 | 下班提醒（默认 18:00）、闲逛、打瞌睡、跟随鼠标、始终置顶、气泡台词、系统托盘 |
| 附加产出 | 12 张 240×240 动图 GIF（`media/gifs/`，可当表情包），1 支竖屏宣传片 |
| 可定制 | `config.properties` 十余项配置、命令行参数、`messages.txt` 台词、外部序列帧 / GIF 素材 |

## 画面预览

以下为宣传片截帧（画面中团子均由产品内 `Pet3DView` 实时渲染）：

| 片头 · 你的键盘养了只团子 | 五档手速 · 超神档 HUD |
| --- | --- |
| ![片头](media/screenshots/01-hook.jpg) | ![五档手速](media/screenshots/02-speed-tier.jpg) |
| **12 款皮肤图鉴** | **片尾 · Windows 一键安装** |
| ![12 款皮肤](media/screenshots/03-skins.jpg) | ![片尾](media/screenshots/04-ending.jpg) |

## 宣传片

- 文件：[`media/DeskPet-抖音宣传片-1080x1920.mp4`](media/DeskPet-抖音宣传片-1080x1920.mp4)（1080×1920 / 30fps / 47.9s / H.264 + AAC / 约 19 MB）
- 配音：微软神经语音 `zh-CN-XiaoyiNeural`，逐词时间戳驱动字幕与画面卡点
- 配乐：纯 Python + numpy 合成的原创 BGM（124 BPM）与卡点音效，无第三方音乐版权风险
- 结构：钩子 → 3D 能力 → 五档手速 → 互动技能 → 12 款皮肤 → 贴心功能 → 片尾号召
- 配套：[封面](media/cover.png)、[抖音发布文案](media/copy/抖音发布文案.txt)、[听劝共创版文案](media/copy/抖音发布文案-听劝共创版.txt)

## 快速开始

### 方式一：安装包（推荐，玩家）

1. 下载 [`releases/v1.0.0/DeskPet-Setup-1.0.0.exe`](releases/v1.0.0/DeskPet-Setup-1.0.0.exe)（约 32.4 MB，SHA-256 见 [版本介绍](releases/v1.0.0/版本介绍.md)）。
2. 双击运行，按向导安装；可选创建桌面快捷方式、开机自动启动。
3. 安装完成后自动出现桌宠；之后从开始菜单「3D 桌宠」启动。

系统要求：**Windows 10 / 11 x64**。无需管理员权限、无需安装 Java。详细步骤与常见问题见 [安装说明](docs/安装说明.md)。

### 方式二：从源码运行（开发者）

环境：JDK 8+（源码目标 Java 8）。根目录已带 JNA 依赖 `lib/*.jar`。

```bat
run.bat                                    :: 编译到 out\ 并直接启动
build-jar.bat                              :: Maven 打包 fat-jar → dist\desk-pet.jar
java -jar dist\desk-pet.jar --3d --zoom=1.0
```

### 方式三：自己打安装包

需要 JDK 8+、Maven 3.x、JDK 21（`jpackage`）与 Inno Setup 6.7（解压 / 安装到 `tools\InnoSetup`，不入库）。

```bat
build-installer.bat                        :: 产物 dist\DeskPet-Setup-1.0.0.exe
```

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [产品介绍](docs/产品介绍.md) | 产品定位、使用场景、功能全览、皮肤 / 手速 / 技能 / 等级表、技术亮点、FAQ |
| [使用说明](docs/使用说明.md) | 鼠标操作、状态条读法、右键菜单、全部配置项与命令行参数、自定义台词与素材、存档位置 |
| [安装说明](docs/安装说明.md) | 安装包信息、图形化 / 静默安装、卸载、便携运行、从源码构建、校验与排障 |
| [扩展说明](docs/扩展说明.md) | 架构与类职责、新增皮肤 / 配饰 / 技能 / 手速档 / 配置项、编码规范、贡献流程 |
| [更新日志](docs/更新日志.md) | 各版本变更摘要 |
| [版本发布说明](releases/README.md) | 版本与 `.exe` 安装包的对应关系、命名规则、发版清单 |
| [v1.0.0 版本介绍](releases/v1.0.0/版本介绍.md) | 首个正式版的功能清单、已知限制、安装包校验 |

安装包内另附纯文本版 `使用说明.txt`（安装后位于 `安装目录\docs\使用说明.txt`，开始菜单可直接打开）。

## 版本发布

每个版本在 `releases/` 下对应一个独立目录，内含 **该版本的 `.exe` 安装包**、**版本介绍** 与校验文件：

| 版本 | 发布日期 | 安装包 | 版本介绍 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-20 | [`releases/v1.0.0/DeskPet-Setup-1.0.0.exe`](releases/v1.0.0/DeskPet-Setup-1.0.0.exe) | [`releases/v1.0.0/版本介绍.md`](releases/v1.0.0/版本介绍.md) |

- 分支约定：`master` 为开发主线，`release-x.y.z` 为对应版本的发布分支，版本就绪后打 `vX.Y.Z` 标签。
- 发版流程与命名规则见 [`releases/README.md`](releases/README.md)。

## 目录结构

```
src/main/java/com/deskpet/     源码（约 7700 行，26 个类）
  Main.java, DeskPetApp.java     入口、主循环、菜单 / 托盘 / 图鉴 / 缩放 / 技能调度
  Pet3DModel.java, MeshBuilder.java  程序化建模（椭球 / 胶囊 / 圆环 / 星星 / 盒子）与 12 种团子造型
  Pet3DView.java                 软件 3D 渲染器（光照、超采样、卡通描边、技能与粒子）
  PetSkin.java, PetProgress.java 12 款皮肤定义、经验等级与解锁
  TypingSpeedMeter.java, TypingHook.java, ImeStatus.java  手速五档、全局按键钩子、输入法状态
  PetWindow.java, ImeHudWindow.java, SkinGalleryWindow.java, BubbleWindow.java, TrayManager.java ...
assets/                        图标 icon.ico / icon.png，默认配置与台词 assets/pet/
installer/DeskPet.iss          Inno Setup 安装脚本
docs/                          产品 / 使用 / 安装 / 扩展说明与更新日志
media/                         宣传片、封面、截帧、12 张 GIF、发布文案
releases/v1.0.0/               v1.0.0 安装包与版本介绍（每个版本一个目录）
lib/                           JNA 5.17.0（run.bat 与 javac 直接使用）
build-installer.bat / build-jar.bat / run.bat
```

详细类职责与扩展方法见 [扩展说明](docs/扩展说明.md)。

## 扩展与共创

这个项目还在持续打磨 **人物、图标和功能**，非常欢迎网友与开发者提建议——被采纳的会写进更新日志。

- **提建议 / 反馈 Bug**：[GitHub Issues](https://github.com/LiGWen/desk_pet/issues) 或邮件 [leen_wh@163.com](mailto:leen_wh@163.com)
- **想贡献代码**：先看 [扩展说明](docs/扩展说明.md) 的「贡献流程」，从 `master` 切分支，PR 描述里关联 Issue。
- **欢迎的方向**：新皮肤 / 新配饰 / 新动作 / 新技能 / 新功能（例如摸鱼、干饭、天气）、图标与 UI 优化、文档与文案改进。
- **自己动手**：不改代码也能通过 `config.properties`、`messages.txt` 和自定义 PNG / GIF 素材替换桌宠形象。

## 隐私与安全

- 键盘钩子只读取「发生了一次按键」事件，用于**按键计数、节奏统计与键帽动画**；不读取键值、不保存输入内容、不写按键日志、不联网。
- 成长与设置只保存在本机 `%USERPROFILE%\.deskpet\progress.properties`；卸载时默认保留，删除该文件即可完全重置。
- 安装包未做商业代码签名，Windows SmartScreen 可能提示「未知发布者」，请核对 SHA-256 后运行（见 [安装说明](docs/安装说明.md)）。

## 联系与反馈

- 作者：LiGWen（GitHub [@LiGWen](https://github.com/LiGWen)）
- 邮箱：**leen_wh@163.com**
- 仓库：<https://github.com/LiGWen/desk_pet>
- 建议与 Bug：优先提 [Issue](https://github.com/LiGWen/desk_pet/issues)，方便跟踪与致谢；不方便公开的可以发邮件。
