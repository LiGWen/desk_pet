# 版本发布说明

本目录保存 DeskPet 的每个正式版本：**一个版本对应一个目录、一个 `.exe` 安装包、一份版本介绍**。

## 版本索引

| 版本 | 发布日期 | 安装包（`.exe`） | 安装包大小 | 版本介绍 | 分支 / 标签 |
| --- | --- | --- | --- | --- | --- |
| 1.0.0 | 2026-12-20 | [`v1.0.0/DeskPet-Setup-1.0.0.exe`](v1.0.0/DeskPet-Setup-1.0.0.exe) | 33,920,206 字节（约 32.4 MB） | [`v1.0.0/版本介绍.md`](v1.0.0/版本介绍.md) | `release-1.0.0` · `v1.0.0` |

SHA-256（v1.0.0 安装包）：

```
2f111f62022fe98d0f49c4a6476d5990d1004c0d0f6e51604dccf0cfd31a44e1
```

## 目录约定

```
releases/
  README.md                     本文件：版本索引、命名规则、发版清单
  v1.0.0/
    DeskPet-Setup-1.0.0.exe     v1.0.0 安装包（与安装向导输出的文件名一致）
    版本介绍.md                  v1.0.0 的功能清单、已知限制、校验与升级说明
    SHA256SUMS.txt              该校验文件（sha256sum 格式）
```

- 版本目录名：`vX.Y.Z`（与 Git 标签 `vX.Y.Z` 一致，语义化版本）。
- 安装包文件名：`DeskPet-Setup-X.Y.Z.exe`（由 `installer/DeskPet.iss` 的 `OutputBaseFilename` 生成）。
- 版本介绍文件名：固定 `版本介绍.md`，放在对应版本目录内。
- 分支：`master` 为开发主线；`release-x.y.z` 为对应版本的发布分支，只做该版本的修复与文档更新。

## 下载与校验

1. 从对应版本目录下载 `DeskPet-Setup-X.Y.Z.exe`（不要从第三方渠道下载）。
2. 校验 SHA-256：

```powershell
Get-FileHash .\DeskPet-Setup-1.0.0.exe -Algorithm SHA256
# 或
certutil -hashfile DeskPet-Setup-1.0.0.exe SHA256
```

3. 与版本介绍 / `SHA256SUMS.txt` 中的值比对一致后再运行。

## 发版清单（发布新版本时按顺序执行）

1. **升级版本号**（四处保持一致）：
   - `pom.xml` → `<version>X.Y.Z</version>`；
   - `installer/DeskPet.iss` → `#define MyAppVersion "X.Y.Z"`；
   - `build-installer.bat` → `--app-version X.Y.Z`（如安装包文件名、可选标题含版本号也一并更新）；
   - 文档中的「当前版本」引用（README、产品介绍、使用说明、安装说明）。
2. **更新文档**：在 `docs/更新日志.md` 顶部添加 `## [X.Y.Z] - 日期` 条目；若用户操作或配置有变，同步 `docs/` 与 README。
3. **构建安装包**：`build-installer.bat` → 产物 `dist\DeskPet-Setup-X.Y.Z.exe`。
4. **冒烟验证**：静默安装 → 启动 → 图鉴换装 / 打字档位 / 技能 / 下班提醒 → 卸载；在 `master` 或 release 分支确认无回归。
5. **归档**：新建 `releases/vX.Y.Z/`，放入：
   - `DeskPet-Setup-X.Y.Z.exe`；
   - `版本介绍.md`（照 `v1.0.0/版本介绍.md` 模板：版本信息表、新增 / 变更 / 修复、已知限制、安装与校验、致谢）；
   - `SHA256SUMS.txt`（`sha256sum DeskPet-Setup-X.Y.Z.exe > SHA256SUMS.txt`）。
6. **更新索引**：本文件版本索引表、根 `README.md` 的「版本发布」表、`docs/更新日志.md` 的版本索引表。
7. **提交与打标签**：

```bat
git checkout master
git add -A
git commit -m "release: vX.Y.Z"
git tag -a vX.Y.Z -m "DeskPet vX.Y.Z"
git push origin master
git push origin vX.Y.Z
```

8. **发布分支与同步**：

```bat
:: 新版本：从 master 切 release-x.y.z 并推送
git checkout -b release-X.Y.Z
git push -u origin release-X.Y.Z
:: 旧版本只修 bug：在对应 release 分支提交后，cherry-pick / 合并回 master
git checkout release-1.0.0
```

> 说明：`release-1.0.0` 与 `v1.0.0` 是 v1.0.0 的永久快照；后续大改动在 `master` 上进行，新版本另开 `release-x.y.z`。
> 安装包为二进制文件，每个约 32 MB，请控制仓库体积、避免重复提交同一 `.exe`；历史版本不要删除。

## 当前分支与标签

| 分支 / 标签 | 指向 | 说明 |
| --- | --- | --- |
| `master` | 开发主线 | 可编译、可运行；后续新功能合入这里 |
| `release-1.0.0` | v1.0.0 发布快照 | 仅接受 1.0.x 修复与文档更新 |
| `v1.0.0` | v1.0.0 标签 | 与 `release-1.0.0` 同一提交 |

## 联系方式

- 邮箱：leen_wh@163.com
- Issues：<https://github.com/LiGWen/desk_pet/issues>
