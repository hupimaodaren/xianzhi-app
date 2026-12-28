# 西安志 v0.10.0

## 主要更新：App 内置 MCP 服务（桌面端），开放地方志只读查询给外部 Agent

### 1. MCP 与 App 合二为一（桌面端）
- **零依赖内置 HTTP 服务**：基于 JDK 内置 `com.sun.net.httpserver.HttpServer`（无额外第三方依赖），严格绑定本机回环地址 `127.0.0.1:<port>`，提供 `POST /mcp`（Streamable HTTP JSON-RPC 2.0）与 `GET /health` 健康检查接口。
- **开放 6 个只读地方志查询工具**：
  - `corpus_stats`：全库统计（类目、书目、篇目、版本与文字/带图版）
  - `list_categories`：三大板块与 24 个书目类目
  - `list_books`：按类目或关键词列出书目
  - `get_book_toc`：分页获取指定书目目录
  - `search_articles`：全库 14.8 万篇全文检索（标题命中优先，附上下文片段）
  - `get_article`：读取篇目正文、元数据与上一篇/下一篇导航

### 2. 设置页一键管理
- 在桌面端 **「设置 → MCP 服务」** 新增开关（默认关闭，开启后记忆并随 App 自动启动）、运行状态指示、端口切换（`8765 / 8766 / 9000`）、实时查询计数、**一键复制配置 JSON** 按钮与工具列表展示。
- 可直接粘贴到 Claude Desktop / Cursor / Antigravity 等支持 Streamable HTTP MCP 的客户端中使用：
  ```json
  {
    "mcpServers": {
      "xianzhi": {
        "url": "http://127.0.0.1:8765/mcp"
      }
    }
  }
  ```
- Android 端保持零体积与零权限变化，不显示 MCP 设置卡片。

### 3. 质量与验证
- 新增纯 Kotlin JSON 解析/序列化单元测试与真实 HTTP 端到端集成测试（针对 371 部书全库完成 `health / initialize / tools/list / corpus_stats / search_articles / get_article` 全链路校验），74 项测试全部通过。
- 延续 `v0.9.0` 的学术期刊编辑风 UI（Stitch Option 3）与 `data-v3` 数据规模。
