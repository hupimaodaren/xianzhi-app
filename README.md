# <img src="app/branding/icon.png" width="44" align="top"> 西安志

> 陕西省与西安市公开地方志全文的**全离线**原生阅读、全文检索与本地 MCP 检索客户端。

- **收录规模**：**371 部书 · 148,044 篇 · 24 类目**（西安市 92 部 / 陕西省 113 部 / 省内其他市县 166 部）
- **数据来源**：[西安市地方志办公室](https://xadfz.xa.gov.cn)及陕西省地方志公开文献
- **建设单位**：西安地名协会
- **技术栈**：Kotlin Multiplatform + Compose Multiplatform（Material 3）
- **支持平台**：Android · Windows · macOS（Apple Silicon 原生）
- **最新版本**：[**v0.12.0**](https://github.com/hupimaodaren/xianzhi-app/releases/tag/v0.12.0)

---

## 核心特性

- **开箱即用，全离线运行**：完整数据库与缺字小图全部内置在安装包内，无需联网、无需单独下载数据文件。
- **0.3 秒全库全文检索**：基于 SQLite v2 分块 zlib 压缩 + Boyer-Moore-Horspool 字节匹配 + 多核并发扫描，14.8 万篇全文检索约 0.3 秒出结果；支持**空格多关键词 AND 组合检索**（如 `西安 城墙`）、按书目大类分组、分类头吸附，摘要自动清理表格框线与内嵌标记，点击结果直达正文并居中高亮。
- **学术期刊编辑风排版（浅色宣纸 / 深色夜读）**：支持「Aa 排版」快捷浮层实时调节字号（14–28sp）、行距、主题与字体；内置 **`Cmd/Ctrl+F` 篇内查找栏**（逐处跳转）、2dp 阅读进度细线、回顶按钮、大部头书目目录树实时筛选，并自动记忆阅读进度与支持桌面快捷键。
- **原生志书表格排版（4.7 万+ 表格）**：自动解析并原生渲染 Unicode 框线表（含多级合并表头 `colSpan` 与无外框三线表）、Markdown 管道表及无框空白对齐统计表，双主题自适应、支持宽表横向滚动与单元格内关键词高亮。
- **生僻字、方言音标、数学公式、悼念黑框与原书配图完整呈现**：
  - 内置 **Noto Sans SC + Noto Sans + Plangothic + BabelStone Han** 精简全字库字体（SIL OFL 1.1，**22,531 码位**），完整覆盖全库 CJK Ext A–I 生僻字（如 `𰛴`、`𰻞`、`𪨷`、`𫭼`、`𰉱`、`㠇`、`㸐`）、完整国际音标 IPA 与四声发圈符号，可一键切换系统默认字体；
  - 原生渲染上下分数（`⟦frac⟧`）、化学/数学上下标（`⟦ss⟧`）、求和式（`⟦sum⟧`）及人物悼念黑框（`⟦box:姓名⟧` 与文本拼框），全部可复制、可检索；
  - 3.4 万余张行内音标/符号/生僻字小图已完成双层抢救（高频 4,756 处转原生文字，其余 31,171 张以 4-bit 抗锯齿灰度块内嵌进主库 `inline_glyphs` 表），文字版与带图版均无空白槽位，浅/深双主题透明无底框融合；人物肖像与彩色徽标自动保留原色/灰阶清晰展示；
  - 带图版支持独段与图文混排块级配图自动拆分、撑满显示与点击放大，上游残缺标签自动兜底为柔和 `□` 占位。
- **收藏合集与阅读历史**：支持自定义合集分组管理（新建/重命名/删除/筛选）与最近 200 条阅读记录续读。
- **桌面端内置 MCP 服务**：零外部依赖，在设置页一键开启本机 `http://127.0.0.1:8765/mcp`（Streamable HTTP JSON-RPC 2.0），直接向 Claude Desktop / Cursor / Antigravity 等 AI Agent 开放 6 个只读地方志查询工具。

---

## 版本与数据规模

所有安装包均内置 `data-v4` 数据源（v2 分块 zlib-9 压缩主库 `xianzhi.db`，292 MB，已内置 31,171 张压缩行内小图）：

| 版本 | 适用场景 | 内置内容 |
|---|---|---|
| **纯文字版（主力推荐）** | 日常阅读、快速检索、本地 MCP | `xianzhi.db`（含库内 3.1 万行内小图）+ 缺字小图（`missing_chars`，902 张） |
| **完整图文版（研究版）** | 查阅原书图表、地图、统计表与版面 | `xianzhi_img.db` + 缺字小图 + 原书配图（`content_images`，瘦身剔除 3.4 万冗余小图） |

---

## 下载

最新版本：[**v0.12.0**](https://github.com/hupimaodaren/xianzhi-app/releases/tag/v0.12.0)（数据已全部内置，直接安装即可使用）

| 平台 | 纯文字版 | 完整图文版 |
|---|---|---|
| **Android**（API 24+） | `xianzhi-0.12.0-android-text.apk` | `xianzhi-0.12.0-android-image.apk` |
| **Windows 安装程序**（64 位） | `xianzhi-0.12.0-windows-text.exe` | `xianzhi-0.12.0-windows-image.exe` |
| **Windows 便携免安装**（64 位） | `xianzhi-0.12.0-windows-text-portable.zip` | `xianzhi-0.12.0-windows-image-portable.zip` |
| **macOS**（Apple Silicon） | `xianzhi-0.12.0-macos-arm64.dmg` | — |

同 Release 附带 `SHA256SUMS.txt`，可通过以下命令校验文件完整性：

```bash
# macOS / Linux
shasum -a 256 xianzhi-0.12.0-macos-arm64.dmg

# Windows PowerShell
Get-FileHash xianzhi-0.12.0-windows-text.exe -Algorithm SHA256
```

---

## 界面预览

| 书目总目（三大板块 + 类目网格） | 多级篇目目录树 |
|---|---|
| [![书目总目](docs/screenshots/books.png)](docs/screenshots/books.png) | [![篇目目录](docs/screenshots/toc.png)](docs/screenshots/toc.png) |

| 全库全文检索（分类分组 + 摘要） | 典籍阅读（快捷 Aa 排版浮层） |
|---|---|
| [![全文检索](docs/screenshots/search.png)](docs/screenshots/search.png) | [![典籍阅读](docs/screenshots/reader.png)](docs/screenshots/reader.png) |

| 我的收藏（自定义合集） | 最近阅读 |
|---|---|
| [![我的收藏](docs/screenshots/favorites.png)](docs/screenshots/favorites.png) | [![最近阅读](docs/screenshots/history.png)](docs/screenshots/history.png) |

| 设置（实时排版预览 + 内置 MCP 开关） | |
|---|---|
| [![设置](docs/screenshots/settings.png)](docs/screenshots/settings.png) | |

---

## 安装与使用

### Android
1. 下载文字版或图文版 APK（两者包名独立，可并存安装），允许安装「未知来源」应用。
2. 首次启动（或版本升级时）会自动将内置数据库与图包释放到应用私有目录，并显示实时进度条，完成后即可离线使用。
3. 系统要求：Android 7.0（API 24）及以上。

### macOS
1. 下载 `xianzhi-0.12.0-macos-arm64.dmg`，双击打开并将「西安志」拖入「应用程序」。
2. 因未做 Apple 公证，首次启动若被 Gatekeeper 拦截，请在「系统设置 → 隐私与安全性」底部点击「仍要打开」，或右键图标选择「打开」。
3. 用户设置与收藏数据存放在 `~/Library/Application Support/xianzhi`。
4. 系统要求：macOS 11+，Apple Silicon 原生运行（Intel Mac 需 Rosetta 2）。

### Windows
- **安装程序版（`.exe`）**：双击运行，支持自选安装目录（默认 `%LOCALAPPDATA%\Programs\xianzhi`）。未做代码签名，若 SmartScreen 提示「Windows 已保护你的电脑」，点击「更多信息」→「仍要运行」即可。
- **便携免安装版（`.zip`）**：解压到任意目录后运行 `xianzhi.exe`（文字版）或 `xianzhi-img.exe`（图文版）；不写注册表，删除目录即卸载。
- 用户设置与收藏数据存放在 `%APPDATA%\xianzhi`。系统要求：Windows 10/11 64 位。

---

## 给 AI Agent 接入（内置 MCP 服务）

### 方式一：直接使用桌面版内置 MCP（推荐，v0.10.0+）

无需安装任何额外程序。打开 Windows / macOS 版西安志 → **「设置 → MCP 服务」** → 开启开关（仅监听本机回环 `127.0.0.1`，默认端口 `8765`，可切换 `8766 / 9000`），点击 **「复制配置 JSON」** 粘贴到你的客户端即可：

```json
{
  "mcpServers": {
    "xianzhi": {
      "url": "http://127.0.0.1:8765/mcp"
    }
  }
}
```

兼容 Claude Desktop、Cursor、Antigravity、Windsurf 等支持 Streamable HTTP MCP 的客户端，同时提供 `GET http://127.0.0.1:8765/health` 健康检查。内置开放 **6 个只读工具**：

| 工具名 | 功能 |
|---|---|
| `corpus_stats` | 查询全库统计（类目数、书目数、篇目数、版本与文字/带图形态） |
| `list_categories` | 列出三大板块与 24 个书目类目 |
| `list_books` | 按类目或书名关键词筛选书目 |
| `get_book_toc` | 分页获取指定书目的多级篇目目录 |
| `search_articles` | 14.8 万篇全库全文检索（标题命中优先，返回上下文片段） |
| `get_article` | 读取指定篇目完整正文、元数据与上下篇导航 |

### 方式二：独立命令行 MCP Server

如果未安装桌面版 App，或需要 stdio 模式接入，可使用配套开源项目 **[xianzhi-mcp](https://github.com/hupimaodaren/xianzhi-mcp)**（离线只读，自动复用本机桌面版数据库或单独下载 `xianzhi.db`）。

---

## 开发者指南

仓库采用标准 Kotlin Multiplatform 结构（JDK 17）：

```text
app/
├── shared/       # 跨平台共享层（SQLite v2 读取、并发检索、富文本解析、MCP 服务、Compose UI）
├── desktopApp/   # Windows / macOS 桌面端入口与打包配置
└── androidApp/   # Android 入口（text / image 两个 flavor）
data/             # 本地开发数据工作区（不入 git，含 xianzhi.db 与 missing_chars/）
```

常用命令（在 `app/` 目录下执行）：

```bash
# 运行全部 JVM 单元测试（含检索、目录、收藏、历史、富文本解析与 MCP 端到端测试）
./gradlew :shared:desktopTestRunner

# 本地运行桌面端
./gradlew :desktopApp:run

# 离屏渲染应用截图到 desktopApp/build/screenshots
./gradlew :desktopApp:screenshot
```

---

## 更新日志

- **v0.12.0**：全量抢救图文包中 34,436 张行内音标/生僻字/符号小图（高频 3,265 图 / 4,756 处转原生 Unicode 文字，其余 31,171 张以 4-bit 抗锯齿灰度块内嵌进主库 `inline_glyphs` 表仅增 +8.72 MB，文字版彻底告别空白槽位，带图包减重逾 120 MB）；新增原生数学/化学公式渲染（`⟦frac⟧` / `⟦ss⟧` / `⟦sum⟧`）；`missing_chars` 由 1,716 清理至 902 张（含 24 张表格截图、26 张公式图、27 张纯文本图与 737 张方言 IPA 图，并修复《延川县志》原网页 45 槽位错位）；修复人物肖像与彩色徽标误染剪影问题；内置字体扩充至 22,531 码位（新增 Noto Sans 完整 IPA 与四声发圈）；数据源升级至 `data-v4`。
- **v0.11.0**：新增原生志书表格渲染引擎（覆盖全库 47,109 张 Unicode 框线表、多级合并表头、无外框三线表、Markdown 管道表及无框空白对齐表）；扩充全字库字体至 22,389 码位（新增 BabelStone Han）并将缺字图由 2,798 清理至 1,716 张；新增 `⟦box:姓名⟧` 与文本拼框悼念黑框原生渲染；支持空格多关键词 AND 组合检索、摘要净化与多词高亮；阅读页新增 `Cmd/Ctrl+F` 篇内查找栏、快捷键、阅读进度线与回顶按钮；大部头目录树新增实时筛选栏；自动过滤 19,956 篇文末残留 `---`。
- **v0.10.1**：修复带图版图文混排/连排配图退化为 `［配图］` 的问题（覆盖全库 6,254 篇）；句中行内符号/生僻字小图支持从带图版 `content_images/` 自动内嵌渲染；App 端兜底清洗全库 5 种残缺 `<IMG>`/`OLDSRC` 标签为柔和 `□`；修补 `data-v3` 主库中《第一卷·总类》44 处核实缺字（含 32 处「𰛴河」`U+306F4`）；全面重写 README。
- **v0.10.0**：桌面端零依赖内置本地 HTTP MCP 服务（`127.0.0.1:8765/mcp`），开放 6 个只读地方志查询工具，设置页支持一键开关、端口切换与复制配置 JSON。
- **v0.9.0**：基于 Stitch Option 3 学术期刊编辑风全面重构六大页面视觉层次与留白节奏。
- **v0.8.1**：内置 Noto Sans SC + Plangothic 精简全字库字体与一键开关；缺字小图升级为真实宽高比等比缩放 + 去纸底透明墨迹蒙版。
- **v0.8.0**：引入 Horspool 字节匹配、整块预筛与多核并发扫描，全库检索提速 5× 以上（约 0.3 秒）；收藏/历史写库异步化。
- **v0.7.0**：全库由 81 部扩容至 371 部 / 148,044 篇，首页升级为「西安市 / 陕西省 / 其他市县」三大板块与 24 类目，数据源升级至 `data-v3`。
- **v0.6.0**：新增 macOS Apple Silicon 原生 DMG，确立「宣纸 · 墨 · 朱砂」视觉体系。
- **v0.2.0 – v0.5.1**：SQLite v2 分块 zlib 压缩、多级可展开目录树、全文检索分组高亮、独立收藏合集与最近阅读历史。

---

## 版权与开源协议

- **内容版权**：地方志正文及配图著作权归西安市地方志办公室及各编纂单位所有，仅供个人学习与研究使用，转载请注明出处。
- **代码协议**：本仓库软件代码采用 [MIT](LICENSE) 协议开源；内置字体基于 Noto Sans SC、Noto Sans、Plangothic 与 BabelStone Han（SIL OFL 1.1）；志书数据文件随安装包内置分发，不适用 MIT 协议。
