# <img src="app/branding/icon.png" width="48" align="top"> 西安志

把西安市及陕西省地方志办公室官网公开归档的地方志全文，做成离线可读、可全文检索的原生 App。

- **数据来源**：[xadfz.xa.gov.cn](http://xadfz.xa.gov.cn)（西安市地方志办公室官网）及陕西省地方志公开文献
- **建设单位**：西安地名协会
- **技术栈**：Kotlin Multiplatform + Compose Multiplatform（Material 3）
- **目标平台**：Android + Windows + macOS（iOS 预留）
- **发布形态**：文字版（主力）+ 带图版（研究）

## 数据规模

全库共 **24 类目、371 部书、148,044 篇** 正文（涵盖西安市 92 部、陕西省 113 部、省内其他市县 166 部），已全部内置在安装包内。

| 版本 | 主库 | 图片资源 | 说明 |
|---|---|---|---|
| 文字版 | `xianzhi.db`（283 MB，v2 分块压缩） | 缺字图（`missing_chars` + `missing_chars_sx`） | 主力版，离线即用、检索约 0.3 秒 |
| 带图版 | `xianzhi_img.db`（283 MB，v2 分块压缩） | 缺字图 + 配图（`content_images_sx`） | 研究版，完整呈现原书面貌 |

## 功能

- **浏览**：三大板块（西安市 / 陕西省 / 其他市县）筛选 + 响应式多列类目网格 → 书目 → 多级篇目目录树 → 阅读；目录树支持任意层级展开/收起、一键全部展开/收起、记忆展开状态
- **阅读**：正文内快捷「Aa 排版」浮层（实时调字号 14–28sp、行距、宣纸浅色/夜读深色/跟随系统主题、全字库/系统默认字体切换）、阅读位置记忆、上一篇/下一篇（桌面支持左右方向键）、正文长按/拖拽选择复制
- **生僻字与缺字图**：内置精简全字库字体（Noto Sans SC + Plangothic，SIL OFL 1.1，100% 覆盖全库 Ext A–G 生僻字，支持一键切换系统默认字体）；`⟦img:文件名⟧` 缺字小图按真实宽高比随字号等比缩放并自动去底适配浅/深主题；带图版配图撑满可点击放大
- **检索**：多核并发 + Horspool 整块预筛全库全文检索（14.8 万篇约 0.3 秒），结果按书目大分类分组展示并支持一键全展开/全收起与分类头吸附；支持提醒阈值与单次上限配置；点击直达正文并定位高亮关键词；返回还原原滚动位置
- **收藏**：阅读时一键收藏篇目，自定义合集分组管理；支持新建/重命名/删除合集、按合集筛选浏览、在收藏对话框内一步新建合集
- **设置**：实时排版预览（含生僻字 `𰛴河` 示例）与档位步进控制、全字库/系统字体切换、三段式主题切换、检索阈值档位控制、最近阅读历史（点击续读）、关于页（含 GitHub 官方发布与反馈渠道）

## 应用截图

| 书目总目（三栏网格 + 地域筛选） | 篇目目录 |
|---|---|
| [![书目总目](docs/screenshots/books.png)](docs/screenshots/books.png) | [![篇目目录](docs/screenshots/toc.png)](docs/screenshots/toc.png) |

| 全文检索（按书目分类分组） | 典籍阅读（含快捷 Aa 排版） |
|---|---|
| [![全文检索](docs/screenshots/search.png)](docs/screenshots/search.png) | [![典籍阅读](docs/screenshots/reader.png)](docs/screenshots/reader.png) |

| 我的收藏（按合集分组） | 最近阅读 |
|---|---|
| [![我的收藏](docs/screenshots/favorites.png)](docs/screenshots/favorites.png) | [![最近阅读](docs/screenshots/history.png)](docs/screenshots/history.png) |

| 设置（实时排版预览 + 档位控制） | |
|---|---|
| [![设置](docs/screenshots/settings.png)](docs/screenshots/settings.png) | |

## 下载

最新版本：[**v0.8.1**](https://github.com/hupimaodaren/xianzhi-app/releases/tag/v0.8.1)

数据已全部内置，无需单独下载数据文件。

| 平台 | 纯文字版 | 完整图文版 |
|---|---|---|
| Android | `xianzhi-0.8.1-android-text.apk` | `xianzhi-0.8.1-android-image.apk` |
| Windows 安装程序 | `xianzhi-0.8.1-windows-text.exe` | `xianzhi-0.8.1-windows-image.exe` |
| Windows 便携免安装 | `xianzhi-0.8.1-windows-text-portable.zip` | `xianzhi-0.8.1-windows-image-portable.zip` |
| macOS（Apple Silicon） | `xianzhi-0.8.1-macos-arm64.dmg` | — |

同一 Release 内提供 `SHA256SUMS.txt`，下载后可校验完整性：

```bash
# Windows PowerShell
Get-FileHash xianzhi-0.8.1-windows-text.exe -Algorithm SHA256

# macOS
shasum -a 256 xianzhi-0.8.1-macos-arm64.dmg
```

> 说明：早期 `data v1` Release 中的数据资产已清空；当前 CI 构建数据源统一为 `data-v3`，数据随安装包内置分发。

### v0.8.1 主要更新（全字库生僻字开关 + 缺字小图等比缩放与无底框融合）

1. **内置全字库字体与一键开关**：合并 **Noto Sans SC** 与 **Plangothic（遍黑体）**（SIL OFL 1.1，单文件仅 6.64 MB），100% 覆盖全库 14.8 万篇正文涉及的全部 CJK Ext A–G 生僻字（如 `𰛴`、`𰻞`、`𪨷`、`𫭼`、`㠇`、`㸐`）；在设置页和阅读页「Aa 排版」浮层均可随时在「全字库字体 / 系统默认」间切换。
2. **缺字小图渲染升级**：按小图真实宽高比计算 `sp` 占位尺寸，严格随 14–28sp 字号与系统字体缩放同步放大缩小；解码时自适应去除扫描纸底并转为透明墨迹蒙版，浅色宣纸与深色夜读模式下均无底框且与正文墨色自然融合。

### v0.8.0 主要更新（性能优化 + Stitch 全新简洁 UI）

1. **全文检索提速 5× 以上**：针对 371 部 / 14.8 万篇大库引入 Boyer-Moore-Horspool 匹配器、整块预筛、流式游标遍历（`Db.queryEach`）、多核协程并发扫描以及线程复用 `Inflater` 零额外拷贝解压，14.8 万篇全库检索耗时由 1.5–2.9 秒降至约 0.3 秒。
2. **代码精简与稳定性**：消除两端重复的行转换、时间格式化、关键词高亮与合集选项行代码；收藏与阅读历史写库全面异步化（不阻塞 UI 线程）；检索页新检索自动取消旧任务；缺字图新增 LRU 内存缓存；Android 首启复制大库支持实时进度条。
3. **Stitch 全新简洁布局**：依据 Stitch 生成的「宣纸 · 墨 · 朱砂」设计规范全面升级六大页面——首页采用响应式多列类目网格 + 地域筛选胶囊 + 快捷检索条；阅读页顶栏新增「Aa 排版」快捷浮层；设置页改为实时排版预览 + 干净档位步进控制；浅色宣纸与深色夜读双主题统一适配关键词高亮与纸面细线层次。

### v0.7.0 主要更新（全省地方志库扩容 + 三大板块分类）

1. **规模扩容（81 部 → 371 部 / 148,044 篇）**：入库陕西全省地方志书并更新原有 28 部重复志书，补齐《长安区志（1990～2010）》与《重修辋川志校注（清）》，补全 1,469 张唯一小字图及 360 处无图缺字。
2. **三大板块 + 24 子栏目**：首页按「西安市（92 部）/ 陕西省（113 部）/ 其他市县（166 部）」两级分区展示，数据源 Release 升级为 `data-v3`（主库 282.9 MB，v2 分块压缩格式）。

### v0.6.0 主要更新（界面美化 + macOS 版）

1. **全新界面语言**：以「宣纸 / 墨 / 朱砂」为基调重做视觉层，统一全站构件与留白节奏。
2. **macOS 版发布**：新增 Apple Silicon 原生 DMG，桌面端三平台统一构建与数据路径。

### v0.5.1 / v0.5.0 / v0.4.0 / v0.3.x / v0.2.0 历史更新

- **v0.5.1**：阅读页段落缓存、分类按需查询、桌面端设置异步合并写入。
- **v0.5.0**：新增「最近阅读」历史（封顶 200 条）与正文长按/拖拽选择复制。
- **v0.4.0**：引入 SQLite v2 分块 zlib 压缩格式（库体积减少 63.6%），剥离 `material-icons-extended` 与冗余原生库。
- **v0.3.2 / v0.3.1 / v0.3.0**：检索结果按分类分组与分类头吸附、软/硬阈值分级检索、独立收藏库（`favorites.db`）与自定义合集管理。
- **v0.2.0**：多级可展开目录树、官方编纂排序修正、全文检索命中上下文与正文定位高亮。

## 安装与使用

### Android

1. 下载对应 APK（文字版体积小，推荐日常阅读；图文版适合研究原书面貌）
2. 安装时需允许「未知来源」应用
3. 首次启动会释放内置数据库到应用私有目录（显示实时进度），完成后即刻离线使用
4. 系统要求：Android 7.0（API 24）及以上

### macOS

1. 下载 `xianzhi-0.8.1-macos-arm64.dmg`，双击打开后把「西安志」拖入「应用程序」
2. 首次启动会被 Gatekeeper 拦截（未做代码签名与公证）：在「系统设置 → 隐私与安全性」页底部点击「仍要打开」，或对 App 右键选择「打开」
3. 设置与数据存放在 `~/Library/Application Support/xianzhi`
4. 系统要求：macOS 11 及以上，Apple Silicon（M 系列）原生运行；Intel Mac 需通过 Rosetta 2 运行

### Windows

**安装程序版（.exe）**：

1. 双击运行安装程序，可选择安装路径（默认 `%LOCALAPPDATA%\Programs\xianzhi`）
2. 因未购买代码签名证书，SmartScreen 可能提示「Windows 已保护你的电脑」，点击「更多信息」→「仍要运行」即可
3. 安装完成后从开始菜单启动

**便携免安装版（.zip）**：

1. 解压到任意目录（建议英文路径）
2. 运行 `xianzhi.exe`（文字版）或 `xianzhi-img.exe`（图文版）
3. 不写注册表、不生成开始菜单快捷方式，删除目录即完全卸载
4. 设置与数据存放在 `%APPDATA%\xianzhi`

系统要求：Windows 10/11 64 位。

## 给 Agent / Harness 使用（MCP Server）

本 App 的志书库不仅能用来阅读，还可以**直接接入本机 Agent**（WorkBuddy / DeepSeek Harness / Trae / Claude Desktop / Cursor / Windsurf 等）做全文检索。

配套项目：**[西安地方志 MCP Server](https://github.com/hupimaodaren/xianzhi-mcp)** —— 全离线、只读、无需联网与 API Key。

| 方式 | 说明 |
|------|------|
| **用本 App 桌面版自带的数据库**（已安装用户推荐） | 无需额外下载。Windows EXE 安装版位于 `%APPDATA%\xianzhi\data\`，便携版位于解压目录 `app/resources/data/`；macOS 版位于 `~/Library/Application Support/xianzhi/data/`。MCP Server 会自动发现 |
| **从 MCP 仓库单独下载** | 未装本 App 也能用：[xianzhi-mcp Releases](https://github.com/hupimaodaren/xianzhi-mcp/releases) 提供 v2 压缩版 `xianzhi.db`，与 `xianzhi-mcp.exe` 放同一目录即可 |

## 版权声明

**地方志正文及配图著作权归西安市地方志办公室及各编纂单位所有**，仅供个人学习研究使用，转载请注明出处。

本仓库「软件代码」采用 [MIT](LICENSE) 协议开源；数据文件以「内置分发」形式随安装包发布，不适用 MIT 协议。
